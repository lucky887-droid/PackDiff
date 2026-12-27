package io.packdiff;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ReportsTest {
    @TempDir Path root;

    @Test void folderListSupportsUnicodeAndRejectsUnexpectedLines() throws Exception {
        Path a = Files.createDirectories(root.resolve("before α/mods"));
        Path b = Files.createDirectories(root.resolve("after β/mods"));
        Path list = Files.writeString(root.resolve("folders.txt"), "\uFEFF" + a + "\r\n" + b + "\r\n");
        String[] args = {"--folders", list.toString(), "--check"};
        assertEquals(0, Main.run(args, System.out, System.err));
        Files.writeString(list, a + "\n" + b + "\n" + root);
        assertEquals(2, Main.run(args, System.out, System.err));
    }

    @Test void cliCreatesNewFilesOnlyAndRedactsRootsAndContents() throws Exception {
        Path before = Files.createDirectories(root.resolve("old/config")).getParent();
        Path after = Files.createDirectories(root.resolve("new/config")).getParent();
        Files.writeString(after.resolve("config/設定.ini"), "PRIVATE_VALUE");
        Path report = root.resolve("report.json");
        String[] args = {before.toString(), after.toString(), "--check", "--output", report.toString(), "--json"};
        assertEquals(1, Main.run(args, System.out, System.err));
        String text = Files.readString(report);
        assertFalse(text.contains("PRIVATE_VALUE"));
        assertFalse(text.contains(root.getFileName().toString()));
        assertTrue(text.contains("設定.ini"));
        var change = JsonParser.parseString(text).getAsJsonObject().getAsJsonArray("changes").get(0).getAsJsonObject();
        assertEquals("ADDED", change.get("status").getAsString());
        assertTrue(change.get("before").isJsonNull());
        assertEquals(2, Main.run(args, System.out, System.err));
        assertEquals(text, Files.readString(report));
    }

    @Test void cliExitCodesAndEmptyReport() throws Exception {
        var folder = Files.createDirectories(root.resolve("mods")).toString();
        var bytes = new ByteArrayOutputStream();
        try (var stream = new PrintStream(bytes)) {
            assertEquals(0, Main.run(new String[]{folder, folder, "--check"}, stream, stream));
            assertTrue(bytes.toString().contains("0 differences"));
            assertEquals(2, Main.run(new String[]{folder, folder, "--bad"}, stream, stream));
            assertEquals(0, Main.run(new String[]{"--help"}, stream, stream));
        }
    }

    @Test void markdownCannotBreakOutOfCodeSpans() throws IOException {
        var item = new Comparison.Item(Comparison.Kind.MOD, "id", "evil\u0060\n![x](https://example.org)",
                "1", "Fabric", "mods/test.jar", "f".repeat(64));
        var result = Comparison.between(List.of(), List.of(item), List.of());
        var output = new StringWriter();
        Reports.write(result, false, output);
        assertFalse(output.toString().contains("\n!["));
        assertEquals(6, output.toString().chars().filter(c -> c == 96).count());
    }

    @Test void reportsHaveConsistentOrderingAndCoverage() throws IOException {
        var sample = Demo.sample();
        var md = new StringWriter();
        var json = new StringWriter();
        Reports.write(sample, false, md);
        Reports.write(sample, true, json);
        assertEquals(8, sample.differences());
        assertFalse(md.toString().contains("Birch Library"));
        assertTrue(json.toString().contains("Birch Library"));
        assertTrue(md.toString().contains("## Repacked (1)"));
        var second = new StringWriter();
        Reports.write(Demo.sample(), false, second);
        assertEquals(md.toString(), second.toString());
    }
}
