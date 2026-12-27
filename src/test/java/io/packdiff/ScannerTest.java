package io.packdiff;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.zip.*;

import static io.packdiff.Comparison.*;
import static io.packdiff.Comparison.Status.*;
import static org.junit.jupiter.api.Assertions.*;

class ScannerTest {
    @TempDir Path root;
    Path a, b;

    @BeforeEach void create() throws IOException {
        a = Files.createDirectories(root.resolve("one/mods"));
        b = Files.createDirectories(root.resolve("two/mods"));
    }

    static void jar(Path file, String... pairs) throws IOException {
        try (var out = new ZipOutputStream(Files.newOutputStream(file))) {
            for (int i = 0; i < pairs.length; i += 2) {
                var entry = new ZipEntry(pairs[i]);
                entry.setTime(1234567890000L);
                out.putNextEntry(entry);
                out.write(pairs[i + 1].getBytes(java.nio.charset.StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
    }

    void fabric(Path dir, String name, String version, String payload) throws IOException {
        jar(dir.resolve(name), "fabric.mod.json", """
                {"schemaVersion":1,"id":"tree","name":"Tree","version":"%s"}
                """.formatted(version), "NeverLoad.class", payload);
    }

    Comparison compare() throws IOException {
        return PackScanner.compare(a.getParent(), b.getParent(), ignored -> {});
    }

    @Test void fabricMatchesByIdAcrossNamesAndVersions() throws IOException {
        fabric(a, "tree-2.jar", "2", "abc");
        fabric(b, "older.JAR", "1", "abc");
        var result = compare();
        assertEquals(1, result.count(UPDATED));
        assertEquals("Tree", result.changes().getFirst().name());
        assertEquals("2", result.changes().getFirst().before().version());
        assertEquals("1", result.changes().getFirst().after().version());
        assertTrue(result.warnings().getFirst().contains("Fabric Loader"));
    }

    @Test void identifiesRepackAndRenameSeparately() throws IOException {
        fabric(a, "one.jar", "1", "a");
        Files.copy(a.resolve("one.jar"), b.resolve("other.jar"));
        assertEquals(1, compare().count(RENAMED));
        fabric(b, "other.jar", "1", "b");
        assertEquals(1, compare().count(REPACKED));
    }

    @Test void readsForgeMultiModAndManifest() throws IOException {
        jar(a.resolve("test.jar"), "META-INF/mods.toml", """
                modLoader="javafml"
                [[mods]]
                modId="first"
                version="${file.jarVersion}"
                displayName="Green"
                [[mods]]
                modId="second"
                version="4"
                """, "META-INF/MANIFEST.MF", "Manifest-Version: 1.0\r\nImplementation-Version: 3.2\r\n\r\n");
        var result = compare();
        assertEquals(2, result.count(REMOVED));
        var first = result.changes().getFirst().before();
        assertEquals("3.2", first.version());
        assertEquals("Forge", first.loader());
    }

    @Test void readsNeoForgeAndQuilt() throws IOException {
        jar(a.resolve("test.jar"), "META-INF/neoforge.mods.toml", "[[mods]]\nmodId='neo'\nversion='2'\n");
        jar(b.resolve("quilt.jar"), "quilt.mod.json", """
                {"quilt_loader":{"id":"quilt_test","version":"1","metadata":{"name":"Quilt demo"}}}
                """);
        var result = compare();
        assertEquals("Quilt", result.changes().getFirst().after().loader());
        assertEquals("Quilt demo", result.changes().getFirst().name());
        assertEquals("NeoForge", result.changes().getLast().before().loader());
    }

    @Test void duplicateIdsKeepAllFilesAndWarn() throws IOException {
        fabric(a, "one.jar", "1", "1");
        fabric(a, "two.jar", "2", "2");
        Files.copy(a.resolve("one.jar"), b.resolve("one.jar"));
        var result = compare();
        assertEquals(1, result.count(UNCHANGED));
        assertEquals(1, result.count(REMOVED));
        assertTrue(result.warnings().getFirst().contains("Duplicate"));
    }

    @Test void directModsDirectoryAndUnchanged() throws IOException {
        fabric(a, "one.jar", "1", "");
        Files.copy(a.resolve("one.jar"), b.resolve("one.jar"));
        Files.writeString(a.resolve("disabled.jar.disabled"), "ignored");
        Files.writeString(a.getParent().resolve("options.txt"), "ignored");
        var result = PackScanner.compare(a, b, ignored -> {});
        assertEquals(1, result.count(UNCHANGED));
        assertEquals(0, result.differences());
    }

    @Test void configAndScriptsAreRecursiveButSavesAndLogsAreExcluded() throws IOException {
        for (String folder : List.of("config", "defaultconfigs", "scripts", "kubejs", "saves", "logs")) {
            var path = Files.createDirectories(a.getParent().resolve(folder + "/inner"));
            Files.writeString(path.resolve("test"), "first");
        }
        Files.writeString(Files.createDirectories(b.getParent().resolve("config/inner")).resolve("test"), "second");
        var result = compare();
        assertEquals(1, result.count(CHANGED));
        assertEquals(3, result.count(REMOVED));
        assertEquals(2, result.changes().stream().filter(c -> c.kind() == Kind.SCRIPT).count());
    }

    @Test void rejectsMaliciousAndOversizedMetadataWithoutExtraction() throws IOException {
        jar(a.resolve("oversize.jar"), "fabric.mod.json", "a".repeat(ModMetadata.MAX_DESCRIPTOR + 1));
        jar(a.resolve("broken.jar"), "../../outside", "escape", "fabric.mod.json", "{oops");
        jar(a.resolve("deep.jar"), "fabric.mod.json", "[".repeat(2000) + "]".repeat(2000));
        jar(a.resolve("toml.jar"), "META-INF/mods.toml", "bad = " + "[".repeat(512) + "]".repeat(512));
        Files.writeString(a.resolve("invalid.jar"), "not a jar");
        Files.writeString(b.resolve("invalid.jar"), "changed");
        var result = compare();
        assertEquals(6, result.warnings().size());
        assertEquals(1, result.count(CHANGED));
        assertFalse(Files.exists(root.resolve("outside")));
    }

    @Test void rejectsUnknownAndMissingRoots() {
        assertThrows(IOException.class, () -> PackScanner.compare(root, b, ignored -> {}));
        assertThrows(IOException.class, () -> PackScanner.compare(root.resolve("missing"), b, ignored -> {}));
    }

    @Test void skipsSymlinkIfSupported() throws IOException {
        var target = Files.writeString(root.resolve("elsewhere"), "do not scan");
        try {
            Files.createSymbolicLink(a.resolve("alias.jar"), target);
        } catch (IOException | UnsupportedOperationException denied) {
            if (File.separatorChar == '/') throw denied;
            Assumptions.abort("File system cannot create symlinks");
        }
        var result = compare();
        assertTrue(result.changes().isEmpty());
        assertTrue(result.warnings().getFirst().contains("skipped link"));
    }

    @Test void interruptionCancelsTheScan() throws IOException {
        fabric(a, "cancel.jar", "1", "abc");
        try {
            assertThrows(CancellationException.class, () -> PackScanner.compare(a, b,
                    ignored -> Thread.currentThread().interrupt()));
        } finally {
            Thread.interrupted();
        }
    }

    @Test void oversizedConfigFailsInsteadOfReportingFalseRemoval() throws IOException {
        Path config = Files.createDirectories(b.getParent().resolve("config"));
        try (var file = new RandomAccessFile(config.resolve("huge").toFile(), "rw")) {
            file.setLength(64L * 1024 * 1024 + 1);
        }
        assertThrows(IOException.class, this::compare);
    }
}
