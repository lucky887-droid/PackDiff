package io.packdiff;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

import static io.packdiff.Comparison.*;

final class Reports {
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().serializeNulls().create();

    static void save(Comparison comparison, boolean json, Path output) throws IOException {
        try (var writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW)) {
            write(comparison, json, writer);
        }
    }

    static void write(Comparison result, boolean json, Writer writer) throws IOException {
        if (json) {
            JSON.toJson(result, writer);
            writer.write("\n");
            return;
        }
        writer.write("# PackDiff changelog\n\n");
        writer.write(summary(result) + "\n");
        if (!result.warnings().isEmpty()) {
            writer.write("\n## Review before sharing\n\n");
            for (String warning : result.warnings()) writer.write("- " + code(warning) + "\n");
        }
        for (Status status : Status.values()) {
            if (status == Status.UNCHANGED || result.count(status) == 0) continue;
            writer.write("\n## " + title(status) + " (" + result.count(status) + ")\n\n");
            for (Change c : result.changes()) {
                if (c.status() != status) continue;
                writer.write("- " + title(c.kind()) + " " + code(c.name()));
                if (c.kind() == Kind.MOD) {
                    if (!c.item().id().isBlank()) writer.write(" (" + code(c.item().id()) + ")");
                    writer.write(" · " + describe(c.before()));
                    if (c.before() != null && c.after() != null) writer.write(" → ");
                    writer.write(describe(c.after()));
                }
                writer.write("\n");
            }
        }
    }

    private static String describe(Item item) {
        if (item == null) return "";
        String version = item.version().isEmpty() ? "" : item.version() + " · ";
        return code(version + item.file());
    }

    // Keep mod-supplied names inside a single Markdown code span, even inside a list.
    private static String code(String value) {
        return "\u0060" + value.replace('\u0060', 'ˋ').replaceAll("\\R", " ") + "\u0060";
    }

    static String title(Enum<?> e) {
        return e.name().charAt(0) + e.name().substring(1).toLowerCase(Locale.ROOT);
    }

    static String summary(Comparison result) {
        return result.differences() + " differences · " + result.count(Status.UNCHANGED)
                + " unchanged · " + result.warnings().size() + " warnings";
    }
}
