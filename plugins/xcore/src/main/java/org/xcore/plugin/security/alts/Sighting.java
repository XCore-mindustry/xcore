package org.xcore.plugin.security.alts;

import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.Set;

/**
 * One connection as the game thread or an ingress worker saw it, before it is hashed and stored.
 * Holds plain values only, no game objects.
 *
 * @param copresent other accounts online on this server from the same address at the time
 */
public record Sighting(String uuid, @Nullable String usid, @Nullable String ip, String name, String server,
                       Instant at, Via via, Set<String> copresent) {
    public Sighting {
        copresent = copresent == null ? Set.of() : Set.copyOf(copresent);
        name = name == null ? "" : name;
    }

    public enum Via {
        /** The player joined. */
        JOIN("join"),
        /** A banned account tried to connect and was refused: its current address and device. */
        BAN_DENIED("ban-denied");

        public final String key;

        Via(String key) {
            this.key = key;
        }
    }
}
