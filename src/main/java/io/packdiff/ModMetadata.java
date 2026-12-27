package io.packdiff;

import com.google.gson.*;
import com.google.gson.stream.JsonReader;
import org.tomlj.Toml;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.jar.Manifest;
import java.util.zip.ZipFile;

/** Reads only recognised descriptor entries. No class loading, extraction or nested archives. */
record ModMetadata(String id, String name, String version, String loader) {
    static final int MAX_DESCRIPTOR = 256 * 1024;
    private static final List<String> FORMATS = List.of("quilt.mod.json", "fabric.mod.json",
            "META-INF/neoforge.mods.toml", "META-INF/mods.toml");

    static List<ModMetadata> read(Path path) throws IOException {
        checkDirectorySize(path);
        try (var zip = new ZipFile(path.toFile())) {
            for (String entry : FORMATS) {
                if (zip.getEntry(entry) == null) continue;
                String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes(zip, entry))).toString();
                if (entry.endsWith(".json")) return List.of(json(text, entry.startsWith("quilt")));
                return toml(text, entry.contains("neoforge") ? "NeoForge" : "Forge", zip);
            }
            return List.of();
        } catch (RuntimeException | StackOverflowError badDescriptor) {
            throw new IOException("Invalid mod metadata", badDescriptor);
        }
    }

    // ZipFile allocates its index when opened. Reject oversized or ZIP64 directories first.
    private static void checkDirectorySize(Path path) throws IOException {
        try (var channel = FileChannel.open(path, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)) {
            long length = channel.size();
            int n = (int) Math.min(length, 65535 + 22);
            var tail = ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN);
            channel.position(length - n);
            while (tail.hasRemaining()) if (channel.read(tail) < 0) throw new EOFException();
            for (int i = n - 22; i >= 0; i--) {
                if (tail.getInt(i) != 0x06054b50 || i + 22 + Short.toUnsignedInt(tail.getShort(i + 20)) != n) continue;
                if (i >= 20 && tail.getInt(i - 20) == 0x07064b50) break;
                if (Integer.toUnsignedLong(tail.getInt(i + 12)) > 8L * 1024 * 1024) break;
                if (Short.toUnsignedInt(tail.getShort(i + 10)) == 65535) break;
                return;
            }
            throw new IOException("Unsupported ZIP directory");
        }
    }

    private static byte[] bytes(ZipFile zip, String name) throws IOException {
        var entry = zip.getEntry(name);
        if (entry.getSize() > MAX_DESCRIPTOR || entry.getCompressedSize() > MAX_DESCRIPTOR * 2L)
            throw new IOException("Descriptor too large");
        try (var stream = zip.getInputStream(entry)) {
            byte[] data = stream.readNBytes(MAX_DESCRIPTOR + 1);
            if (data.length > MAX_DESCRIPTOR) throw new IOException("Descriptor exceeded read limit");
            return data;
        }
    }

    private static ModMetadata json(String text, boolean quilt) throws IOException {
        var reader = new JsonReader(new StringReader(text));
        reader.setStrictness(Strictness.STRICT);
        reader.setNestingLimit(64);
        JsonObject data = JsonParser.parseReader(reader).getAsJsonObject();
        if (reader.peek() != com.google.gson.stream.JsonToken.END_DOCUMENT) throw new IOException("Trailing data");
        if (quilt) data = data.getAsJsonObject("quilt_loader");
        JsonObject meta = quilt ? data.getAsJsonObject("metadata") : data;
        return checked(data.get("id").getAsString(),
                meta != null && meta.has("name") ? meta.get("name").getAsString() : null,
                data.get("version").getAsString(), quilt ? "Quilt" : "Fabric");
    }

    private static List<ModMetadata> toml(String text, String loader, ZipFile zip) throws IOException {
        var document = Toml.parse(text, org.tomlj.TomlParseOptions.sourceless().withMaxNestingDepth(64));
        var mods = document.getArray("mods");
        if (document.hasErrors() || mods == null || mods.size() > 128) throw new IOException("Invalid TOML");
        var result = new ArrayList<ModMetadata>();
        String manifest = "META-INF/MANIFEST.MF";
        String jarVersion = null;
        if (zip.getEntry(manifest) != null) {
            jarVersion = new Manifest(new ByteArrayInputStream(bytes(zip, manifest)))
                    .getMainAttributes().getValue("Implementation-Version");
        }
        var seen = new HashSet<String>();
        for (int i = 0; i < mods.size(); i++) {
            var mod = mods.getTable(i);
            String version = mod.getString("version");
            if ("${file.jarVersion}".equals(version)) version = jarVersion;
            var info = checked(mod.getString("modId"), mod.getString("displayName"), version, loader);
            if (!seen.add(info.id())) throw new IOException("Repeated mod ID");
            result.add(info);
        }
        return result;
    }

    private static ModMetadata checked(String id, String name, String version, String loader) throws IOException {
        if (id == null || !id.matches("[a-zA-Z0-9_.-]{1,128}")) throw new IOException("Invalid ID");
        return new ModMetadata(id, name == null || name.isBlank() ? id : clean(name),
                version == null ? "" : clean(version), loader);
    }

    private static String clean(String text) throws IOException {
        if (text.length() > 256) throw new IOException("Field too long");
        return text.replaceAll("[\\p{Cc}\\p{Cf}]", " ").strip();
    }
}
