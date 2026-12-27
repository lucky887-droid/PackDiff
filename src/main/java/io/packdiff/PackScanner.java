package io.packdiff;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.*;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;

import static io.packdiff.Comparison.*;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** One bounded scan per side. An incomplete scan fails rather than reporting false removals. */
final class PackScanner {
    enum Scope {
        AUTO("Auto"), MODS("Mods only"), PACK("Pack roots");
        private final String label;
        Scope(String label) { this.label = label; }
        @Override public String toString() { return label; }
    }
    private static final long MIB = 1024L * 1024;
    private static final int MAX_ENTRIES = 30_000;
    private static final long MAX_BYTES = 16_384 * MIB;
    private static final List<String> FOLDERS = List.of("mods", "config", "defaultconfigs", "kubejs", "scripts");

    private final List<Item> items = new ArrayList<>();
    private final List<String> warnings;
    private final String side;
    private final Consumer<String> progress;
    private final int entryLimit;
    private final byte[] block = new byte[64 * 1024];
    private int visited;
    private long bytes;

    private PackScanner(String side, List<String> warnings, Consumer<String> progress, int entryLimit) {
        this.side = side;
        this.warnings = warnings;
        this.progress = progress;
        this.entryLimit = Math.min(MAX_ENTRIES, entryLimit);
    }

    static Comparison compare(Path before, Path after, Consumer<String> progress) throws IOException {
        return compare(before, after, Scope.AUTO, progress, ignored -> {});
    }

    static Comparison compare(Path before, Path after, Scope requested, Consumer<String> progress,
                              Consumer<Scope> selected) throws IOException {
        return compare(before, after, requested, progress, selected, MAX_ENTRIES);
    }

    static Comparison compare(Path before, Path after, Scope requested, Consumer<String> progress,
                              Consumer<Scope> selected, int entryLimit) throws IOException {
        var warnings = new ArrayList<String>();
        var left = new PackScanner("Before", warnings, progress, entryLimit);
        var right = new PackScanner("After", warnings, progress, entryLimit);
        Path a = before.toAbsolutePath().normalize();
        Path b = after.toAbsolutePath().normalize();
        Scope scope = left.resolve(a, requested);
        if (right.resolve(b, requested) != scope)
            throw new IOException("Mixed scopes. Select two pack roots or two mods folders.");
        selected.accept(scope);
        left.scan(a, scope);
        right.scan(b, scope);
        return Comparison.between(left.items, right.items, warnings);
    }

    private void countEntry() throws IOException {
        interrupt();
        if (++visited > entryLimit)
            throw new IOException(side + " exceeds the " + String.format(Locale.ROOT, "%,d", entryLimit)
                    + " entry limit.");
    }

    private Scope resolve(Path root, Scope requested) throws IOException {
        if (!Files.isDirectory(root, NOFOLLOW_LINKS) || link(root)) {
            throw new IOException(side + " must be an existing local folder, not a link.");
        }
        if (requested != Scope.AUTO) return requested;
        boolean namedMods = root.endsWith("mods");
        boolean children = false;
        for (String folder : FOLDERS) {
            Path child = root.resolve(folder);
            if (Files.notExists(child, NOFOLLOW_LINKS)) continue;
            if (link(child) || Files.isDirectory(child, NOFOLLOW_LINKS)) children = true;
        }
        if (!children) return Scope.MODS;
        try (var stream = Files.newDirectoryStream(root)) {
            for (Path path : stream) {
                countEntry();
                if (namedMods || (isJar(path) && !Files.isDirectory(path, NOFOLLOW_LINKS)))
                    throw new IOException(side + " is ambiguous. Choose Mods only (--scope mods) "
                            + "or Pack roots (--scope pack).");
            }
        } catch (DirectoryIteratorException e) {
            throw e.getCause();
        }
        return Scope.PACK;
    }

    private void scan(Path root, Scope scope) throws IOException {
        if (scope == Scope.MODS) {
            visit(root, "mods", Kind.MOD, 0);
            if (items.isEmpty() && !root.endsWith("mods"))
                throw new IOException(side + " has no JARs. Select a mods folder or a pack root.");
            return;
        }
        boolean pack = false;
        for (String folder : FOLDERS) {
            Path child = root.resolve(folder);
            if (Files.notExists(child, NOFOLLOW_LINKS)) continue;
            if (link(child)) {
                warnings.add(side + ": skipped linked folder " + folder);
                continue;
            }
            if (!Files.isDirectory(child, NOFOLLOW_LINKS)) continue;
            pack = true;
            Kind kind = switch (folder) {
                case "mods" -> Kind.MOD;
                case "config", "defaultconfigs" -> Kind.CONFIG;
                default -> Kind.SCRIPT;
            };
            visit(child, folder, kind, 0);
        }
        if (!pack) throw new IOException(side + " has no supported pack folders.");
    }

    private static boolean link(Path file) throws IOException {
        if (Files.isSymbolicLink(file)) return true;
        // A Windows junction is a reparse point, but is not necessarily a Java symbolic link.
        return File.separatorChar == '\\' && ((int) Files.getAttribute(file, "dos:attributes", NOFOLLOW_LINKS)
                & 0x400) != 0;
    }

    private static boolean isJar(Path path) {
        return path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar");
    }

    private void visit(Path folder, String prefix, Kind kind, int depth) throws IOException {
        if (depth > 24) throw new IOException(side + " exceeds the 24-level folder limit.");
        try (var entries = Files.newDirectoryStream(folder)) {
            for (Path path : entries) {
                countEntry();
                if (kind == Kind.MOD && (!isJar(path) || Files.isDirectory(path, NOFOLLOW_LINKS))) continue;
                String relative = prefix + "/" + path.getFileName();
                if (relative.length() > 1024 || relative.matches("(?s).*[\\p{Cc}\\p{Cf}].*"))
                    throw new IOException(side + " has an unsafe or overly long filename.");
                if (link(path)) {
                    warnings.add(side + ": skipped link " + relative);
                    continue;
                }
                var attrs = Files.readAttributes(path, BasicFileAttributes.class, NOFOLLOW_LINKS);
                if (attrs.isDirectory() && kind != Kind.MOD) visit(path, relative, kind, depth + 1);
                if (!attrs.isRegularFile()) continue;
                progress.accept(side + "  /  " + relative);
                String digest = hash(path, attrs.size(), kind == Kind.MOD ? 512 * MIB : 64 * MIB);
                if (kind == Kind.MOD) addJar(path, relative, digest);
                else items.add(new Item(kind, "", relative, "", "", relative, digest));
                if (items.size() > MAX_ENTRIES) throw new IOException(side + " has too many items.");
                var end = Files.readAttributes(path, BasicFileAttributes.class, NOFOLLOW_LINKS);
                if (attrs.size() != end.size() || !attrs.lastModifiedTime().equals(end.lastModifiedTime())
                        || !Objects.equals(attrs.fileKey(), end.fileKey())) {
                    throw new IOException(side + " changed while scanning. Close Minecraft and try again.");
                }
            }
        } catch (DirectoryIteratorException e) {
            throw e.getCause();
        }
    }

    private void addJar(Path file, String relative, String digest) throws IOException {
        List<ModMetadata> info;
        try {
            info = ModMetadata.read(file);
        } catch (IOException e) {
            info = List.of();
        }
        if (info.isEmpty()) {
            warnings.add(side + ": missing, invalid or unsupported metadata in " + relative
                    + ". Check descriptor limits, ID, version and duplicate keys. Matched by filename.");
            items.add(new Item(Kind.MOD, "", file.getFileName().toString(), "", "Unknown", relative, digest));
        }
        for (var mod : info) {
            if (mod.version().isBlank())
                warnings.add(side + ": unknown version for " + mod.id() + " in " + relative
                        + ". Check the manifest and file properties.");
            if (mod.loader().equals("Fabric") && (file.getFileName().toString().startsWith(".")
                    || !relative.endsWith(".jar") || Files.isHidden(file)))
                warnings.add(side + ": inventoried " + relative
                        + " although Fabric Loader 0.20.1 skips this filename or hidden file.");
            items.add(new Item(Kind.MOD, mod.id(), mod.name(), mod.version(), mod.loader(), relative, digest));
        }
    }

    private String hash(Path path, long size, long limit) throws IOException {
        if (size > limit || bytes + size > MAX_BYTES)
            throw new IOException(side + " exceeds a file or total size limit. See SECURITY.md.");
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
        long read = 0;
        try (var in = Files.newInputStream(path, NOFOLLOW_LINKS)) {
            for (int n; (n = in.read(block)) != -1;) {
                interrupt();
                read += n;
                if (read > size) throw new IOException(side + " changed during the scan.");
                digest.update(block, 0, n);
            }
        }
        if (read != size) throw new IOException(side + " changed during the scan.");
        bytes += read;
        return HexFormat.of().formatHex(digest.digest());
    }

    private static void interrupt() {
        if (Thread.currentThread().isInterrupted()) throw new CancellationException();
    }
}
