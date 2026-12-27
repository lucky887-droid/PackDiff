package io.packdiff;

import com.google.gson.Strictness;
import com.google.gson.stream.JsonToken;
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
        var fields = new HashMap<String, String>();
        readFields(reader, quilt ? Section.QUILT_ROOT : Section.FABRIC, fields);
        if (reader.peek() != JsonToken.END_DOCUMENT) throw new IOException("Trailing data");
        String version = fields.get("version");
        if (version == null || version.isBlank()) throw new IOException("Missing version");
        return checked(fields.get("id"), fields.get("name"), version, quilt ? "Quilt" : "Fabric");
    }

    // Stream only the relevant objects. A JSON tree would silently replace duplicate identity keys.
    private enum Section { FABRIC, QUILT_ROOT, QUILT_LOADER, QUILT_METADATA }

    private static void readFields(JsonReader reader, Section section, Map<String, String> fields) throws IOException {
        reader.beginObject();
        var seen = new HashSet<String>();
        while (reader.hasNext()) {
            String key = reader.nextName();
            if (!seen.add(key)) throw new IOException("Duplicate metadata key");
            if (section == Section.QUILT_ROOT && key.equals("quilt_loader")) {
                readFields(reader, Section.QUILT_LOADER, fields);
            } else if (section == Section.QUILT_LOADER && key.equals("metadata")) {
                readFields(reader, Section.QUILT_METADATA, fields);
            } else if (switch (section) {
                case FABRIC -> key.equals("id") || key.equals("version") || key.equals("name");
                case QUILT_ROOT -> false;
                case QUILT_LOADER -> key.equals("id") || key.equals("version");
                case QUILT_METADATA -> key.equals("name");
            }) {
                if (reader.peek() != JsonToken.STRING) throw new IOException("Expected string field");
                fields.put(key, reader.nextString());
            } else reader.skipValue();
        }
        reader.endObject();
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
            version = resolveVersion(version, jarVersion, document.getTable("properties"));
            var info = checked(mod.getString("modId"), mod.getString("displayName"), version, loader);
            if (!seen.add(info.id())) throw new IOException("Repeated mod ID");
            result.add(info);
        }
        return result;
    }

    // Bound both the intermediate string and total substitutions, including nested references.
    private static String resolveVersion(String text, String jarVersion, org.tomlj.TomlTable props) {
        int cursor = 0;
        int replacements = 0;
        while (text != null && text.length() <= 256) {
            int start = text.indexOf("${", cursor);
            if (start < 0) return text;
            int end = text.indexOf('}', start);
            if (end < 0 || !text.startsWith("${file.", start)) break;
            String key = text.substring(start + 7, end);
            if (!key.matches("[a-zA-Z0-9_-]{1,128}")) break;
            if (start > cursor && text.charAt(start - 1) == '$') {
                // Commons Lang consumes the escape and leaves a literal marker. Never rescan it.
                text = text.substring(0, start - 1) + text.substring(start);
                cursor = end;
                continue;
            }
            if (++replacements > 16) break;
            Object value = key.equals("jarVersion") ? jarVersion : props == null ? null : props.get(List.of(key));
            if (!(value instanceof String || value instanceof Number || value instanceof Boolean)) break;
            String scalar = value.toString();
            if (scalar.length() > 256 || scalar.isBlank()) break;
            text = text.substring(0, start) + scalar + text.substring(end + 1);
            cursor = start; // Resolve nested references only from the inserted value onward.
        }
        return "";
    }

    private static ModMetadata checked(String id, String name, String version, String loader) throws IOException {
        String pattern = switch (loader) {
            case "Fabric", "Quilt" -> "[a-z][a-z0-9_-]{1,63}";
            case "Forge" -> "[a-z][a-z0-9_]{1,63}";
            case "NeoForge" -> "(?=.{2,64}$)[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)*";
            default -> throw new IOException("Unsupported descriptor");
        };
        if (id == null || !id.matches(pattern)) throw new IOException("Invalid ID");
        return new ModMetadata(id, name == null || name.isBlank() ? id : clean(name),
                version == null ? "" : clean(version), loader);
    }

    private static String clean(String text) throws IOException {
        if (text.length() > 256) throw new IOException("Field too long");
        return text.replaceAll("[\\p{Cc}\\p{Cf}]", " ").strip();
    }
}
