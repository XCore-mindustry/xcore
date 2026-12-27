package org.xcore.plugin.database.repository;

import arc.util.Strings;
import org.bson.Document;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * The identity of every record of one game mode, read once, so that a list of installed files
 * finds its records without a query per file. It answers what
 * {@link MapDataRepository#findByFileName(String, String)} and then
 * {@link MapDataRepository#find(String, String, String, String)} answer; keep the three alike.
 */
final class MapRecordIndex {
    /** How many records by name and author those queries look at. */
    private static final int ALIAS_LIMIT = 10;

    /** The stored fields as they are: {@code null} when missing, which matches no query. */
    private record Stored(Object id, String name, String author, String fileName, String gameMode) {
    }

    private record Alias(String name, String author) {
    }

    private final String gameMode;
    private final Map<String, List<Stored>> byFile = new HashMap<>();
    private final Map<Alias, List<Stored>> byAlias = new HashMap<>();

    /** {@code records}: those of {@code gameMode} in any case, in storage order. */
    MapRecordIndex(Iterable<Document> records, String gameMode) {
        this.gameMode = gameMode;
        for (Document record : records) {
            var stored = new Stored(record.get("_id"), text(record, "name"), text(record, "author"),
                    text(record, "file_name"), text(record, "game_mode"));
            if (stored.fileName != null) {
                byFile.computeIfAbsent(fold(stored.fileName), ignored -> new ArrayList<>(1)).add(stored);
            }
            if (stored.name != null && stored.author != null) {
                byAlias.computeIfAbsent(new Alias(fold(stored.name), fold(stored.author)),
                        ignored -> new ArrayList<>(1)).add(stored);
            }
        }
    }

    /** The id of the record that serves {@code map}, or {@code null}. */
    Object find(MapDataRepository.InstalledMap map, Predicate<String> installed) {
        if (map.fileName() != null && !map.fileName().isBlank()) {
            var sameFile = byFile.getOrDefault(fold(map.fileName()), List.of());
            for (Stored record : sameFile) {
                if (map.fileName().equals(record.fileName) && gameMode.equals(record.gameMode)) return record.id;
            }
            if (sameFile.size() == 1) return sameFile.getFirst().id;
        }
        if (map.name() == null || map.author() == null) return null;

        var exact = aliases(map.name(), map.author()).stream()
                .filter(record -> map.name().equals(record.name) && map.author().equals(record.author)
                        && gameMode.equals(record.gameMode))
                .limit(ALIAS_LIMIT)
                .filter(record -> MapDataRepository.aliasAllowed(record.fileName, map.fileName(), installed))
                .findFirst();
        if (exact.isPresent()) return exact.get().id;

        var matches = aliases(Strings.stripColors(map.name()), Strings.stripColors(map.author())).stream()
                .limit(ALIAS_LIMIT)
                .filter(record -> MapDataRepository.aliasAllowed(record.fileName, map.fileName(), installed))
                .toList();
        return matches.size() == 1 ? matches.getFirst().id : null;
    }

    private List<Stored> aliases(String name, String author) {
        return byAlias.getOrDefault(new Alias(fold(name), fold(author)), List.of());
    }

    private static String text(Document record, String field) {
        return record.get(field) instanceof String value ? value : null;
    }

    /** Equal for two strings exactly when MongoDB's case-insensitive regex matches them. */
    static String fold(String value) {
        return value.codePoints()
                // Turkish dotted capital I and dotless i match only themselves there.
                .map(c -> c == 'İ' || c == 'ı' ? c : Character.toLowerCase(Character.toUpperCase(c)))
                .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
                .toString();
    }
}
