package io.packdiff;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class ScopeTest {
    @TempDir Path root;

    private Path make(String side, int version) throws IOException {
        Path folder = Files.createDirectories(root.resolve(side + "/mods"));
        ScannerTest.jar(folder.resolve("example.jar"), "fabric.mod.json",
                "{\"id\":\"example\",\"version\":\"" + version + "\"}");
        return folder;
    }

    private int check(Path a, Path b, String... flags) {
        var args = new ArrayList<>(List.of(a.toString(), b.toString(), "--check"));
        args.addAll(List.of(flags));
        return Main.run(args.toArray(String[]::new), System.out, System.err);
    }

    @ParameterizedTest
    @ValueSource(strings = {"mods", "config", "defaultconfigs", "kubejs", "scripts"})
    void asymmetricThenSymmetric(String child) throws IOException {
        Path a = make("A", 1);
        Path b = make("B", 2);
        assertEquals(1, check(a,b));
        for (Path path : List.of(a,b)) {
            Files.writeString(Files.createDirectories(path.resolve(child)).resolve("settings.txt"), "same");
            assertEquals(2, check(a,b));
            assertEquals(2, check(b,a));
            assertEquals(1, check(a,b,"--scope","mods"));
            assertEquals(1, check(a.getParent(), b.getParent(), "--scope","pack"));
            assertEquals(1, check(a.getParent(), b.getParent()));
            var result = PackScanner.compare(a,b,PackScanner.Scope.MODS,x->{},s->assertEquals(PackScanner.Scope.MODS,s));
            assertEquals(1, result.changes().size());
            assertEquals(1, result.count(Comparison.Status.UPDATED));
        }
        assertEquals(0, check(a,b,"--scope","pack"));
    }

    @Test void arbitraryFolderNamesAndMixedScopes() throws IOException {
        Path a = make("A",1);
        Path b = make("B",2);
        assertEquals(2, check(a,b.getParent()));
        assertEquals(2, check(a,b,"--scope","bad"));
        assertEquals(2, check(a,b,"--scope","pack","--scope","mods"));
        ScannerTest.jar(a.getParent().resolve("server.jar"), "META-INF/MANIFEST.MF", "");
        assertEquals(2, check(a.getParent(),b.getParent()));
        assertEquals(1, check(a.getParent(),b.getParent(),"--scope","pack"));
    }
}
