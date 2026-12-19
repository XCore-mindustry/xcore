package org.xcore.plugin.security.alts;

import org.jspecify.annotations.Nullable;
import org.xcore.plugin.security.alts.AltLink.Kind;
import org.xcore.plugin.security.alts.AltLink.Strength;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * The linking rule: which accounts belong with the subject, and how strongly. Pure, one hop only,
 * so a shared café IP can never chain strangers together.
 *
 * <ul>
 *   <li><b>device</b>: the same USID on the same server. USIDs are per server address, so devices
 *   are never compared across servers.</li>
 *   <li><b>ip</b>: the same address, used within {@link #IP_WINDOW} of each other, on an address
 *   no more than {@code sharedIpAccounts} accounts used in {@link #CROWD_WINDOW}.</li>
 *   <li><b>net</b>: the same /24 or /48 within {@link #NET_WINDOW}, under the same crowd rule. Weak:
 *   shown, never acted on.</li>
 *   <li><b>household</b>: one of the two was online from the same address when the other joined.
 *   Two people, most likely: that address is household evidence, never ip evidence, and never acts.</li>
 *   <li><b>discord</b>: both accounts are linked to one Discord account.</li>
 * </ul>
 * Staff marks come last: a dismissed pair is left out and a confirmed one is shown as confirmed.
 */
public final class AltLinks {
    public static final Duration IP_WINDOW = Duration.ofDays(7);
    public static final Duration NET_WINDOW = Duration.ofDays(1);
    public static final Duration CROWD_WINDOW = Duration.ofDays(30);

    private AltLinks() {
    }

    /**
     * @param own          the subject's records
     * @param candidates   other accounts' records sharing a device, address or network with them
     * @param crowd        accounts per ip or net key within {@link #CROWD_WINDOW}, counted over the whole ledger
     * @param sameDiscord  other accounts linked to the subject's Discord account
     * @param marks        staff marks of pairs with the subject, by the other account's uuid
     */
    public static Result links(String subject, Collection<ConnectionRecord> own, Collection<ConnectionRecord> candidates,
                               Map<String, Integer> crowd, int sharedIpAccounts, Set<String> sameDiscord,
                               Map<String, AltMark.Kind> marks) {
        Map<String, Builder> builders = new LinkedHashMap<>();
        Set<String> skippedIps = new HashSet<>();
        Set<String> household = households(subject, own, candidates);

        for (ConnectionRecord mine : own) {
            for (ConnectionRecord theirs : candidates) {
                if (theirs.uuid().equals(subject)) continue;
                if (mine.device() != null && mine.device().equals(theirs.device()) && mine.server().equals(theirs.server())) {
                    builder(builders, theirs).device(mine.server());
                }
                if (mine.ip() != null && mine.ip().equals(theirs.ip())) {
                    if (crowd.getOrDefault(mine.ip(), 0) > sharedIpAccounts) {
                        skippedIps.add(mine.ip());
                    } else if (household.contains(pair(theirs.uuid(), mine.ip()))) {
                        builder(builders, theirs).kinds.add(Kind.HOUSEHOLD);
                    } else if (mine.gapMillis(theirs) <= IP_WINDOW.toMillis()) {
                        builder(builders, theirs).ip(mine.ip(), theirs.lastSeen());
                    }
                }
                if (mine.net() != null && mine.net().equals(theirs.net())
                        && !household.contains(pair(theirs.uuid(), theirs.ip()))
                        && crowd.getOrDefault(mine.net(), 0) <= sharedIpAccounts
                        && mine.gapMillis(theirs) <= NET_WINDOW.toMillis()) {
                    builder(builders, theirs).kinds.add(Kind.NET);
                }
            }
        }
        for (String uuid : sameDiscord) {
            if (!uuid.equals(subject)) builders.computeIfAbsent(uuid, Builder::new).kinds.add(Kind.DISCORD);
        }
        for (var mark : marks.entrySet()) {
            if (mark.getValue() == AltMark.Kind.CONFIRMED && !mark.getKey().equals(subject)) {
                builders.computeIfAbsent(mark.getKey(), Builder::new).kinds.add(Kind.CONFIRMED);
            }
        }
        // Where and when a linked account was seen counts every record of it, not only the ones that matched.
        for (ConnectionRecord theirs : candidates) {
            Builder builder = builders.get(theirs.uuid());
            if (builder != null) builder.seen(theirs);
        }

        List<AltLink> links = new ArrayList<>();
        for (Builder builder : builders.values()) {
            if (marks.get(builder.uuid) == AltMark.Kind.DISMISSED) continue;
            AltLink link = builder.build();
            if (link != null) links.add(link);
        }
        links.sort(AltLink.ORDER);
        return new Result(links, skippedIps.size());
    }

    /**
     * The (account, address) pairs where the two were online together: on that address they are
     * a household, whichever of their records showed it.
     */
    private static Set<String> households(String subject, Collection<ConnectionRecord> own,
                                          Collection<ConnectionRecord> candidates) {
        Set<String> together = new HashSet<>();
        for (ConnectionRecord mine : own) {
            for (ConnectionRecord theirs : candidates) {
                if (mine.ip() == null || !mine.ip().equals(theirs.ip())) continue;
                if (mine.copresent().contains(theirs.uuid()) || theirs.copresent().contains(subject)) {
                    together.add(pair(theirs.uuid(), mine.ip()));
                }
            }
        }
        return together;
    }

    private static String pair(String uuid, @Nullable String ip) {
        return uuid + "|" + ip;
    }

    static Strength strength(Set<Kind> kinds) {
        if (kinds.contains(Kind.CONFIRMED)) return Strength.CONFIRMED;
        if (kinds.contains(Kind.DISCORD) || (kinds.contains(Kind.DEVICE) && kinds.contains(Kind.IP))) {
            return Strength.DEFINITIVE;
        }
        if (kinds.contains(Kind.DEVICE)) return Strength.STRONG;
        if (kinds.contains(Kind.IP)) return Strength.MEDIUM;
        if (kinds.contains(Kind.HOUSEHOLD)) return Strength.HOUSEHOLD;
        if (kinds.contains(Kind.NET)) return Strength.WEAK;
        return null;
    }

    private static Builder builder(Map<String, Builder> builders, ConnectionRecord record) {
        return builders.computeIfAbsent(record.uuid(), Builder::new);
    }

    /** The links, strongest first, and how many addresses were too shared to link anybody. */
    public record Result(List<AltLink> links, int sharedIpsSkipped) {
        public Result {
            links = List.copyOf(links);
        }
    }

    private static final class Builder {
        final String uuid;
        final EnumSet<Kind> kinds = EnumSet.noneOf(Kind.class);
        final Set<String> deviceServers = new TreeSet<>();
        final Set<String> ips = new HashSet<>();
        final Set<String> servers = new TreeSet<>();
        Instant recentIp = Instant.EPOCH;
        Instant firstSeen = Instant.MAX;
        Instant lastSeen = Instant.EPOCH;

        Builder(String uuid) {
            this.uuid = uuid;
        }

        void device(String server) {
            kinds.add(Kind.DEVICE);
            deviceServers.add(server);
        }

        void ip(String ip, Instant seen) {
            kinds.add(Kind.IP);
            ips.add(ip);
            if (seen.isAfter(recentIp)) recentIp = seen;
        }

        void seen(ConnectionRecord record) {
            servers.add(record.server());
            if (record.firstSeen().isBefore(firstSeen)) firstSeen = record.firstSeen();
            if (record.lastSeen().isAfter(lastSeen)) lastSeen = record.lastSeen();
        }

        AltLink build() {
            Strength strength = strength(kinds);
            if (strength == null) return null;
            Instant first = firstSeen.equals(Instant.MAX) ? Instant.EPOCH : firstSeen;
            return new AltLink(uuid, strength, kinds, new ArrayList<>(deviceServers), ips.size(), recentIp,
                    first, lastSeen, new ArrayList<>(servers));
        }
    }
}
