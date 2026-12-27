package io.packdiff;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import javax.swing.SwingUtilities;

public final class Main {
    private static final String HELP = """
            PackDiff 1.0.0  |  Compare unpacked Minecraft modpacks offline

            packdiff                                 Open the desktop app
            packdiff BEFORE AFTER [--json] [--output FILE] [--check]

            Select two pack roots or two mods directories. Markdown is the default.
            --json         Include unchanged entries, hashes and warnings in JSON.
            --output FILE  Create a new UTF-8 report. Existing files are protected.
            --check        Return 1 for differences, 0 for none. Errors return 2.
            """;

    public static void main(String[] args) {
        if (args.length == 0) {
            SwingUtilities.invokeLater(Desktop::open);
            return;
        }
        System.exit(run(args, System.out, System.err));
    }

    static int run(String[] args, PrintStream out, PrintStream err) {
        if (args.length == 1 && ("--help".equals(args[0]) || "-h".equals(args[0]))) {
            out.print(HELP);
            return 0;
        }
        try {
            if (args.length < 2 || args[0].startsWith("--") || args[1].startsWith("--"))
                throw new IllegalArgumentException();
            boolean json = false;
            boolean check = false;
            Path output = null;
            for (int i = 2; i < args.length; i++) {
                switch (args[i]) {
                    case "--json" -> json = true;
                    case "--check" -> check = true;
                    case "--output" -> {
                        if (++i >= args.length || output != null || args[i].startsWith("--"))
                            throw new IllegalArgumentException();
                        output = Path.of(args[i]);
                    }
                    default -> throw new IllegalArgumentException();
                }
            }
            var result = PackScanner.compare(Path.of(args[0]), Path.of(args[1]), ignored -> {});
            if (output == null) {
                var writer = new OutputStreamWriter(out, StandardCharsets.UTF_8);
                Reports.write(result, json, writer);
                writer.flush();
                if (out.checkError()) throw new IOException("Could not write the report.");
            } else {
                Reports.save(result, json, output);
                err.println(Reports.summary(result));
            }
            return check && result.differences() != 0 ? 1 : 0;
        } catch (IllegalArgumentException e) {
            err.print(HELP);
        } catch (IOException | com.google.gson.JsonIOException e) {
            err.println("PackDiff: " + message(e));
        }
        return 2;
    }

    static String message(Throwable e) {
        if (e instanceof FileAlreadyExistsException) return "That report already exists. Choose a new name.";
        if (e instanceof FileSystemException) return "Cannot access a file. Check the folder and permissions.";
        if (e instanceof IOException && e.getMessage() != null) return e.getMessage();
        return "Could not complete the operation. Check available space and file permissions.";
    }
}
