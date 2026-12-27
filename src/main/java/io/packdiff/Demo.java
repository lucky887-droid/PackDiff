package io.packdiff;

import java.util.*;
import static io.packdiff.Comparison.*;

/** Synthetic records only. No files are created by the demo. */
final class Demo {
    private static String digest(String seed) {
        try {
            return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                    .digest(seed.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }
    private static Item mod(String name, String version, String digest) {
        String id = name.replace(" ", "_").toLowerCase(Locale.ROOT);
        return new Item(Kind.MOD, id, name, version, "Fabric", "mods/" + id + "-" + version + ".jar", digest(digest));
    }

    private static Item file(Kind kind, String name, String digest) {
        return new Item(kind, "", name, "", "", name, digest(digest));
    }

    static Comparison sample() {
        var common = mod("Birch Library", "1.2.0", "a");
        var before = List.of(common, mod("Aurora Skies", "2.1.4", "1"), mod("Moss Trails", "1.0.2", "2"),
                mod("Lantern Light", "3.0.0", "3"), mod("Copper Pipes", "1.5.0", "4"),
                file(Kind.CONFIG, "config/aurora.json", "5"), file(Kind.SCRIPT, "kubejs/server_scripts/recipes.js", "6"));
        var after = List.of(common, mod("Aurora Skies", "2.2.0", "7"), mod("Map Atlas", "4.3.1", "8"),
                mod("Lantern Light", "3.0.0", "9"), mod("Copper Pipes", "1.6.1", "b"),
                file(Kind.CONFIG, "config/aurora.json", "c"), file(Kind.SCRIPT, "kubejs/server_scripts/recipes.js", "d"),
                mod("River Boats", "1.1.0", "e"));
        return Comparison.between(before, after, List.of());
    }
}
