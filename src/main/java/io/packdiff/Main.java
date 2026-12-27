package io.packdiff;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import javax.swing.SwingUtilities;

public final class Main {
    private static final String HELP = """
            PackDiff %s  |  Compare unpacked Minecraft modpacks offline

            packdiff                                 Open the desktop app
            packdiff BEFORE AFTER [--json] [--output FILE] [--check]
            packdiff --folders FILE [--json] [--output FILE] [--check]

            Select two pack roots or two mods directories. Markdown is the default.
            --folders FILE Read two folder paths from a UTF-8 file, one per line.
            --scope MODE   auto (default), mods (direct JARs only), or pack (pack roots).
            --json         Include unchanged entries, hashes and warnings in JSON.
            --output FILE  Create a new UTF-8 report. Existing files are protected.
            --check        Return 1 for differences, 0 for none. Errors return 2.
            """.formatted(version());

    private static String version() {
        try (var stream = Main.class.getResourceAsStream("/packdiff.version")) {
            if (stream == null) throw new IOException("Missing version resource");
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8).strip();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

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
            if (args.length < 2 || args[1].startsWith("--"))
                throw new IllegalArgumentException();
            String[] folders;
            if (args[0].equals("--folders")) folders = readFolders(Path.of(args[1]));
            else if (args[0].startsWith("--")) throw new IllegalArgumentException();
            else folders = args;
            if (folders[0].isBlank() || folders[1].isBlank()) throw new IllegalArgumentException();
            boolean json = false;
            boolean check = false;
            PackScanner.Scope scope = null;
            Path output = null;
            for (int i = 2; i < args.length; i++) {
                switch (args[i]) {
                    case "--json" -> json = true;
                    case "--check" -> check = true;
                    case "--scope" -> {
                        if (++i >= args.length || scope != null) throw new IllegalArgumentException();
                        scope = PackScanner.Scope.valueOf(args[i].toUpperCase(java.util.Locale.ROOT));
                    }
                    case "--output" -> {
                        if (++i >= args.length || output != null || args[i].startsWith("--"))
                            throw new IllegalArgumentException();
                        output = Path.of(args[i]);
                    }
                    default -> throw new IllegalArgumentException();
                }
            }
            var result = PackScanner.compare(Path.of(folders[0]), Path.of(folders[1]),
                    scope == null ? PackScanner.Scope.AUTO : scope, ignored -> {}, s -> err.println("Scope: " + s));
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

    private static String[] readFolders(Path file) throws IOException {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Choose a regular UTF-8 folder list.");
        try (var in = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
            byte[] bytes = in.readNBytes(262145);
            if (bytes.length > 262144) throw new IOException("Folder list exceeds 256 KiB.");
            String text = StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString();
            if (text.startsWith("\uFEFF")) text = text.substring(1);
            String[] lines = text.lines().toArray(String[]::new);
            if (lines.length != 2) throw new IOException("Expected two paths, one per line.");
            return lines;
        }
    }

    static String message(Throwable e) {
        if (e instanceof FileAlreadyExistsException) return "That report already exists. Choose a new name.";
        if (e instanceof FileSystemException) return "Cannot access a file. Check the folder and permissions.";
        if (e instanceof IOException && e.getMessage() != null) return e.getMessage();
        return "Could not complete the operation. Check available space and file permissions.";
    }
}
