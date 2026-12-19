package org.xcore.plugin.security.alts;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * One account linked to the subject of a lookup, before it is decorated with names and bans.
 *
 * @param deviceServers servers on which both used the same device
 * @param sharedIps     addresses both used close together in time
 * @param recentIp      the latest time the other account used one of those addresses
 */
public record AltLink(String uuid, Strength strength, Set<Kind> kinds, List<String> deviceServers,
                      int sharedIps, Instant recentIp, Instant firstSeen, Instant lastSeen, List<String> servers) {
    public AltLink {
        kinds = Set.copyOf(kinds);
        deviceServers = List.copyOf(deviceServers);
        servers = List.copyOf(servers);
    }

    /** Strongest first, then the most recently seen. */
    public static final Comparator<AltLink> ORDER = Comparator.comparing(AltLink::strength)
            .thenComparing(AltLink::lastSeen, Comparator.reverseOrder())
            .thenComparing(AltLink::uuid);

    public boolean has(Kind kind) {
        return kinds.contains(kind);
    }

    /** Ordered from strongest to weakest; household and weak links never act on anyone. */
    public enum Strength {
        CONFIRMED("confirmed"),
        DEFINITIVE("definitive"),
        STRONG("strong"),
        MEDIUM("medium"),
        HOUSEHOLD("household"),
        WEAK("weak");

        public final String key;

        Strength(String key) {
            this.key = key;
        }
    }

    public enum Kind {
        CONFIRMED("confirmed"),
        DISCORD("discord"),
        DEVICE("device"),
        IP("ip"),
        NET("net"),
        HOUSEHOLD("household");

        public final String key;

        Kind(String key) {
            this.key = key;
        }
    }
}
