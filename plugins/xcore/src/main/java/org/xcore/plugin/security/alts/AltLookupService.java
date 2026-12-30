package org.xcore.plugin.security.alts;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.database.repository.BanDataRepository;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.metrics.MetricsService;
import org.xcore.plugin.metrics.Tags;
import org.xcore.plugin.metrics.XcoreMetrics;
import org.xcore.plugin.model.BanData;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.PlayerPids;
import org.xcore.plugin.security.alts.AltLink.Strength;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Reads the ledger into links, for staff lookups and for the join check. Blocking: call it from the
 * storage executor or a transport thread.
 */
@Singleton
@RequiredArgsConstructor
public class AltLookupService {
    private final ConnectionRepository connections;
    private final AltsStore store;
    private final PlayerDataRepository players;
    private final BanDataRepository bans;
    private final TomlSecretsConfig secrets;
    private final MetricsService metrics;

    /** The links of one account, weak ones included. */
    public Graph graph(String uuid, @Nullable String discordId, Instant now) {
        List<ConnectionRecord> own = connections.ofAccount(uuid);
        ConnectionRepository.Candidates candidates = connections.candidates(uuid, own);
        Set<String> sameDiscord = discordId == null || discordId.isBlank()
                ? Set.of() : new HashSet<>(players.uuidsWithDiscord(discordId));
        // Household records come in on their own read, so pagination cannot drop the protection they give.
        List<ConnectionRecord> others = new ArrayList<>(candidates.records());
        others.addAll(connections.copresentWith(uuid, own));
        Map<String, AltMark.Kind> marks = store.marksOf(uuid);
        AltLinks.Result result = AltLinks.links(uuid, own, others,
                connections.crowd(own, now.minus(AltLinks.CROWD_WINDOW)),
                secrets.moderation.alts.sharedIpAccounts, sameDiscord, marks);
        Set<String> dismissed = new HashSet<>();
        marks.forEach((other, kind) -> {
            if (kind == AltMark.Kind.DISMISSED) dismissed.add(other);
        });
        return new Graph(uuid, own, result.links(), dismissed, result.sharedIpsSkipped(), candidates.truncated());
    }

    /** The active bans of the linked accounts, by uuid. */
    public Map<String, BanData> activeBans(Collection<AltLink> links) {
        Set<String> uuids = new HashSet<>();
        for (AltLink link : links) uuids.add(link.uuid());
        Map<String, BanData> result = new HashMap<>();
        for (BanData ban : bans.activeOf(uuids)) result.putIfAbsent(ban.uuid, ban);
        return result;
    }

    /** A staff lookup: the graph with each account's profile, ban and flag. */
    public Report report(PlayerData subject, boolean includeWeak, Instant now) {
        Graph graph = graph(subject.uuid, subject.discordId, now);
        List<AltLink> links = includeWeak ? graph.links()
                : graph.links().stream().filter(link -> link.strength() != Strength.WEAK).toList();
        Map<String, PlayerData> profiles = new HashMap<>();
        List<String> uuids = links.stream().map(AltLink::uuid).toList();
        for (PlayerData data : players.findByUuids(uuids)) profiles.put(data.uuid, data);
        Map<String, BanData> active = activeBans(links);
        Set<String> flagged = store.flagPartners(subject.uuid);
        List<Entry> entries = new ArrayList<>();
        for (AltLink link : links) {
            entries.add(new Entry(link, profiles.get(link.uuid()), active.get(link.uuid()), flagged.contains(link.uuid())));
        }
        return new Report(subject, graph.own(), entries, graph.sharedIpsSkipped(), graph.truncated());
    }

    /**
     * A staff lookup, written to the lookup log before it is returned: whoever looks is on record,
     * whether or not anything was found.
     */
    public Report lookup(PlayerData subject, boolean includeWeak, Viewer viewer, String server, Instant now) {
        Report report = report(subject, includeWeak, now);
        store.logLookup(new AltsStore.Lookup(now, viewer.type(), viewer.name(), viewer.discordId(), viewer.channel(),
                server, subject.uuid, PlayerPids.orNull(subject.pid), viewer.caseNumber(), report.entries().size()));
        metrics.increment(XcoreMetrics.ALTS_LOOKUPS_TOTAL,
                Tags.of("channel", viewer.channel(), "status", report.entries().isEmpty() ? "empty" : "found"));
        return report;
    }

    /** Who looks, for the lookup log. {@code channel} is {@code console}, {@code game} or {@code discord}. */
    public record Viewer(String type, String name, @Nullable String discordId, String channel,
                         @Nullable Integer caseNumber) {
    }

    /** What one account links to; {@code dismissed} are the accounts staff said are other people. */
    public record Graph(String uuid, List<ConnectionRecord> own, List<AltLink> links, Set<String> dismissed,
                        int sharedIpsSkipped, boolean truncated) {
        public Graph {
            own = List.copyOf(own);
            links = List.copyOf(links);
            dismissed = Set.copyOf(dismissed);
        }
    }

    /** A staff lookup's result. */
    public record Report(PlayerData subject, List<ConnectionRecord> own, List<Entry> entries, int sharedIpsSkipped,
                         boolean truncated) {
        public Report {
            own = List.copyOf(own);
            entries = List.copyOf(entries);
        }

        public List<String> servers() {
            Set<String> servers = new TreeSet<>();
            for (ConnectionRecord record : own) servers.add(record.server());
            return List.copyOf(servers);
        }

        public @Nullable Instant firstSeen() {
            return own.stream().map(ConnectionRecord::firstSeen).min(Instant::compareTo).orElse(null);
        }

        public @Nullable Instant lastSeen() {
            return own.stream().map(ConnectionRecord::lastSeen).max(Instant::compareTo).orElse(null);
        }
    }

    /** One linked account as staff sees it. */
    public record Entry(AltLink link, @Nullable PlayerData profile, @Nullable BanData ban, boolean flagged) {
        public String name() {
            return profile == null ? link.uuid() : profile.nickname;
        }

        public @Nullable Integer pid() {
            return profile == null || !PlayerPids.isAssigned(profile.pid) ? null : profile.pid;
        }
    }
}
