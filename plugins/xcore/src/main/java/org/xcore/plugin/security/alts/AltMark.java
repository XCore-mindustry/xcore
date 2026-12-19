package org.xcore.plugin.security.alts;

import java.time.Instant;

/**
 * Staff's word on a pair of accounts, kept in {@code alt_marks}: {@code dismissed} hides the pair
 * from lookups and frees it from join checks, {@code confirmed} shows it as one person.
 */
public record AltMark(String a, String b, Kind kind, String actor, String reason, Instant at) {

    /** The document id of a pair: the two uuids in order, so both directions are one mark. */
    public static String id(String first, String second) {
        return first.compareTo(second) <= 0 ? first + "|" + second : second + "|" + first;
    }

    public String other(String uuid) {
        return a.equals(uuid) ? b : a;
    }

    public enum Kind {
        DISMISSED("dismissed"),
        CONFIRMED("confirmed");

        public final String key;

        Kind(String key) {
            this.key = key;
        }

        public static Kind parse(String value) {
            for (Kind kind : values()) {
                if (kind.key.equals(value)) return kind;
            }
            return null;
        }
    }
}
