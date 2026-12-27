package io.packdiff;

import java.util.*;
import java.util.stream.Collectors;

/** Immutable, path-relative data shared by the GUI, command line and exporters. */
public record Comparison(List<Change> changes, List<String> warnings) {
    public enum Kind { MOD, CONFIG, SCRIPT }
    public enum Status { ADDED, REMOVED, UPDATED, REPACKED, RENAMED, CHANGED, UNCHANGED }

    public record Item(Kind kind, String id, String name, String version, String loader,
                       String file, String sha256) {
        String key() {
            return kind + ":" + (id.isEmpty() ? "path:" + file : "id:" + id);
        }
        String searchable() {
            return String.join(" ", kind.name(), id, name, version, loader, file, sha256);
        }
    }

    public record Change(Status status, Item before, Item after) {
        Item item() { return after == null ? before : after; }
        String name() { return item().name(); }
        Kind kind() { return item().kind(); }
        String searchText() {
            return (status.name() + " " + (before == null ? "" : before.searchable())
                    + " " + (after == null ? "" : after.searchable())).toLowerCase(Locale.ROOT);
        }
    }

    public Comparison {
        changes = List.copyOf(changes);
        warnings = List.copyOf(warnings);
    }

    public long count(Status status) {
        return changes.stream().filter(c -> c.status == status).count();
    }

    public long differences() {
        return changes.size() - count(Status.UNCHANGED);
    }

    public static Comparison between(List<Item> oldPack, List<Item> newPack, List<String> notes) {
        var warnings = new ArrayList<>(notes);
        var changes = new ArrayList<Change>();
        var left = group(oldPack);
        var right = group(newPack);
        var keys = new TreeSet<>(left.keySet());
        keys.addAll(right.keySet());
        for (String key : keys) {
            var a = left.getOrDefault(key, List.of());
            var b = right.getOrDefault(key, List.of());
            if (a.size() <= 1 && b.size() <= 1) {
                changes.add(compare(a.isEmpty() ? null : a.getFirst(), b.isEmpty() ? null : b.getFirst()));
                continue;
            }
            // Duplicate IDs are ambiguous. Keep every file and never guess a version pairing.
            warnings.add("Duplicate " + key + " (" + a.size() + " before, " + b.size()
                    + " after). Matched these entries by filename.");
            var remaining = new TreeMap<String, Item>();
            for (Item item : b) remaining.put(item.file, item);
            for (Item item : a) changes.add(compare(item, remaining.remove(item.file)));
            for (Item item : remaining.values()) changes.add(compare(null, item));
        }
        changes.sort(Comparator.comparing(Change::status).thenComparing(Change::kind)
                .thenComparing(Change::name, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(c -> c.item().file));
        Collections.sort(warnings);
        return new Comparison(changes, warnings);
    }

    private static Map<String, List<Item>> group(List<Item> items) {
        return items.stream().collect(Collectors.groupingBy(Item::key));
    }

    private static Change compare(Item a, Item b) {
        Status status;
        if (a == null) status = Status.ADDED;
        else if (b == null) status = Status.REMOVED;
        else if (!a.version.isEmpty() && !b.version.isEmpty() && !a.version.equals(b.version)) status = Status.UPDATED;
        else if (!a.sha256.equals(b.sha256)) {
            status = a.kind == Kind.MOD && !a.version.isEmpty() && !b.version.isEmpty()
                    ? Status.REPACKED : Status.CHANGED;
        } else if (!a.file.equals(b.file)) status = Status.RENAMED;
        else status = Status.UNCHANGED;
        return new Change(status, a, b);
    }
}
