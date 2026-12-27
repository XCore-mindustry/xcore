package org.xcore.plugin.service.map;

import arc.util.Strings;
import mindustry.maps.Map;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.service.map.MapSummaryCache.Summary;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/**
 * Finds the stored summary of an installed map among the summaries of one gamemode.
 *
 * <p>A map is known by its file name; a map whose file has no summary is known by its name and
 * author without colours. Case never matters. A key that several summaries share finds none.
 */
public final class MapSummaryIndex {

    /** Holds the place of a key that several summaries share. */
    private static final Summary SHARED = new Summary(null, null, null, null, null, 0, 0);

    private final List<Summary> rows = new ArrayList<>();
    private final java.util.Map<Caseless, Summary> byFile = new HashMap<>();
    /** Built for the first map whose file has no summary: taking the colours off every row is the dear part. */
    private java.util.@Nullable Map<Identity, Summary> byIdentity;

    public MapSummaryIndex(List<Summary> summaries, String mode) {
        for (Summary row : summaries) {
            if (!mode.equalsIgnoreCase(row.mode())) continue;
            rows.add(row);
            if (row.fileName() != null) put(byFile, new Caseless(row.fileName()), row);
        }
    }

    /** The summary of {@code map}, or {@code null} when it has none or it cannot be told which is its own. */
    public @Nullable Summary find(Map map) {
        Summary found = byFile.get(new Caseless(map.file != null ? map.file.name() : map.plainName()));
        if (found == null && !rows.isEmpty()) {
            found = byIdentity().get(new Identity(new Caseless(map.plainName()), new Caseless(map.plainAuthor())));
        }
        return found == SHARED ? null : found;
    }

    private java.util.Map<Identity, Summary> byIdentity() {
        if (byIdentity == null) {
            byIdentity = new HashMap<>();
            for (Summary row : rows) {
                put(byIdentity, new Identity(plain(row.name()), plain(row.author())), row);
            }
        }
        return byIdentity;
    }

    private static <K> void put(java.util.Map<K, Summary> index, K key, Summary row) {
        index.merge(key, row, (first, second) -> SHARED);
    }

    private static Caseless plain(@Nullable String text) {
        return new Caseless(text == null ? "" : Strings.stripColors(text));
    }

    private record Identity(Caseless name, Caseless author) {}

    /** A string that equals another by {@link String#equalsIgnoreCase}, which no {@code toLowerCase} quite does. */
    static final class Caseless {
        private final String text;
        private final int hash;

        Caseless(String text) {
            this.text = text;
            int sum = 0;
            for (int i = 0; i < text.length(); ) {
                int point = text.codePointAt(i);
                // The two steps by which equalsIgnoreCase compares characters.
                sum = 31 * sum + Character.toLowerCase(Character.toUpperCase(point));
                i += Character.charCount(point);
            }
            this.hash = sum;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Caseless that && hash == that.hash && text.equalsIgnoreCase(that.text);
        }

        @Override
        public int hashCode() {
            return hash;
        }
    }
}
