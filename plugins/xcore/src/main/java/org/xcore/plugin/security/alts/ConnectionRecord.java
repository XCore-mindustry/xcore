package org.xcore.plugin.security.alts;

import org.bson.Document;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Set;

/**
 * One document of {@code player_connections}: an account seen on one server from one device and
 * one address. {@code device}, {@code ip} and {@code net} are {@link IdentityKeys} keys, never the
 * values themselves.
 *
 * @param copresent accounts that were online on the same server from the same address when this
 *                  one joined: most likely other people of one household
 * @param origin    whether the ledger had no other record of the account when it opened this one
 */
public record ConnectionRecord(String uuid, String server, @Nullable String device, @Nullable String ip,
                               @Nullable String net, String name, Instant firstSeen, Instant lastSeen,
                               int count, Set<String> copresent, boolean origin) {
    public ConnectionRecord {
        copresent = copresent == null ? Set.of() : Set.copyOf(copresent);
        name = name == null ? "" : name;
    }

    static ConnectionRecord from(Document document) {
        List<String> copresent = document.getList("copresent", String.class, List.of());
        Number count = document.get("count", Number.class);
        return new ConnectionRecord(
                document.getString("uuid"),
                document.getString("server"),
                blankToNull(document.getString("device")),
                blankToNull(document.getString("ip")),
                blankToNull(document.getString("net")),
                document.getString("name"),
                instant(document.get("first_seen")),
                instant(document.get("last_seen")),
                count == null ? 1 : count.intValue(),
                Set.copyOf(copresent),
                document.getBoolean("origin", false));
    }

    /** How far apart in time this and {@code other} were used: zero when they overlap. */
    long gapMillis(ConnectionRecord other) {
        long start = Math.max(firstSeen.toEpochMilli(), other.firstSeen.toEpochMilli());
        long end = Math.min(lastSeen.toEpochMilli(), other.lastSeen.toEpochMilli());
        return Math.max(0, start - end);
    }

    private static Instant instant(Object value) {
        if (value instanceof Date date) return date.toInstant();
        if (value instanceof Instant instant) return instant;
        return Instant.EPOCH;
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
