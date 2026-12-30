package org.xcore.plugin.security.alts;

import arc.util.Log;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.database.repository.BanDataRepository;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.metrics.MetricsService;
import org.xcore.plugin.metrics.Tags;
import org.xcore.plugin.metrics.XcoreMetrics;
import org.xcore.plugin.model.AuditAction;
import org.xcore.plugin.model.AuditActor;
import org.xcore.plugin.model.AuditActorType;
import org.xcore.plugin.model.AuditAppendCommand;
import org.xcore.plugin.model.AuditAppendResult;
import org.xcore.plugin.model.AuditDetails;
import org.xcore.plugin.model.AuditOrigin;
import org.xcore.plugin.model.AuditOriginChannel;
import org.xcore.plugin.model.AuditTarget;
import org.xcore.plugin.model.BanData;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.PlayerPids;
import org.xcore.plugin.security.alts.EvasionPolicy.Action;
import org.xcore.plugin.security.alts.EvasionPolicy.BanRef;
import org.xcore.plugin.security.alts.EvasionPolicy.Finding;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.service.moderation.AuditService;
import org.xcore.plugin.service.network.ModerationProtocolMapper;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The blocking half of a join: writes the sighting, links the account, and decides what its links
 * to banned accounts mean. Runs on the storage executor, after the player was let in.
 */
@Singleton
@RequiredArgsConstructor
public class EvasionEvaluator {
    static final String AUDIT_ACTOR = "alts";
    static final String AUDIT_KIND = "evasion_flag";
    static final Duration FINAL_CHECK_TIMEOUT = Duration.ofSeconds(2);

    private final AltsSettings settings;
    private final IdentityKeys keys;
    private final ConnectionRepository connections;
    private final AltsStore store;
    private final AltLookupService lookup;
    private final PlayerDataRepository players;
    private final BanDataRepository bans;
    private final AuditService audit;
    private final NetworkService network;
    private final MetricsService metrics;
    private final AccountPlaces places;

    public Outcome onJoin(Sighting sighting) {
        IdentityKeys.Keys current = keys.of(sighting.usid(), sighting.ip());
        boolean inserted = connections.record(sighting, current);
        metrics.increment(XcoreMetrics.ALTS_SIGHTINGS_TOTAL,
                Tags.of("via", sighting.via().key, "result", inserted ? "new" : "seen"));

        PlayerData data = players.findByUuid(sighting.uuid());
        boolean newAccount = data == null || data.totalPlayTime < settings.config().newAccountMinutes;
        AltLookupService.Graph graph = lookup.graph(sighting.uuid(), data == null ? null : data.discordId, sighting.at());
        Map<String, BanData> active = graph.links().isEmpty() ? Map.of() : lookup.activeBans(graph.links());
        Outcome found = evasion(sighting, data, newAccount, graph, active);
        return new Outcome(found.notices(), found.denyBy(), newDevice(sighting, current, data),
                OnlineLinks.Links.of(graph, active, sighting.at()));
    }

    /**
     * Set once per place. Taken last, so that a join whose check failed leaves the notice for the
     * next one; a failure here costs that notice only, not the outcome of the ban checks.
     */
    private @Nullable NewDevice newDevice(Sighting sighting, IdentityKeys.Keys current, @Nullable PlayerData data) {
        try {
            var place = new AccountPlaces.Place(sighting.uuid(), sighting.usid(), sighting.ip());
            if (places.judge(place, sighting.at()) != AccountPlaces.Verdict.NEW_DEVICE
                    || !connections.takeNotice(sighting, current)) return null;
            return new NewDevice(sighting.name(), data == null ? null : PlayerPids.orNull(data.pid));
        } catch (RuntimeException error) {
            Log.warn("Alts: the place of @ was not checked: @", sighting.uuid(), error.toString());
            return null;
        }
    }

    private Outcome evasion(Sighting sighting, @Nullable PlayerData data, boolean newAccount, AltLookupService.Graph graph,
                            Map<String, BanData> active) {
        if (active.isEmpty()) return Outcome.NONE;

        Map<String, BanRef> refs = new HashMap<>();
        for (var entry : active.entrySet()) {
            BanData ban = entry.getValue();
            if (ban.banId != null) refs.put(entry.getKey(), new BanRef(ban.banId, ban.expireDate));
        }
        List<Finding> findings = EvasionPolicy.decide(graph.links(), refs, newAccount,
                settings.config().mode(), settings.enforceAllowed(), sighting.at());
        if (findings.isEmpty()) return Outcome.NONE;

        Integer pid = data == null ? null : PlayerPids.orNull(data.pid);
        List<Notice> notices = new ArrayList<>();
        List<BanData> denyRoots = new ArrayList<>();
        for (Finding finding : findings) {
            AltsStore.Saved saved = store.saveFlag(sighting.uuid(), finding, sighting.server(), sighting.at());
            BanData root = active.get(finding.bannedUuid());
            if (finding.action() == Action.DENY) denyRoots.add(root);
            if (saved.news()) {
                metrics.increment(XcoreMetrics.ALTS_FLAGS_TOTAL,
                        Tags.of("rule", finding.rule().key, "action", finding.action().key));
            }
            if (!saved.auditOwed()) continue;
            Notice notice = new Notice(sighting.uuid(), sighting.name(), pid, root.name, PlayerPids.orNull(root.pid),
                    finding.banId(), finding.rule(), finding.action(), finding.signals());
            // The flag acts only once its note is stored; a note that failed is written on the next join.
            if (appendAudit(notice, finding)) store.markAudited(sighting.uuid(), finding.banId(), finding.action());
            if (saved.news()) notices.add(notice);
        }
        return new Outcome(notices, held(sighting.uuid(), denyRoots), null, OnlineLinks.Links.NONE);
    }

    /**
     * The ban to kick for: one of {@code roots} whose deny flag is still stored once the flags
     * are written, and which still holds. Staff may have dismissed a pair, or lifted a ban, while
     * this join was evaluated. A failed read kicks nobody and keeps the notices.
     */
    private @Nullable BanData held(String uuid, List<BanData> roots) {
        if (roots.isEmpty()) return null;
        try {
            Set<Integer> flagged = new HashSet<>();
            for (AltsStore.Flag flag : store.denyFlagsOf(uuid)) flagged.add(flag.banId());
            List<Integer> candidates = new ArrayList<>();
            for (BanData root : roots) {
                if (root.banId != null && flagged.contains(root.banId)) candidates.add(root.banId);
            }
            if (candidates.isEmpty()) return null;
            for (BanData ban : bans.activeByBanIds(candidates, FINAL_CHECK_TIMEOUT)) {
                if (!ban.expired()) return ban;
            }
            return null;
        } catch (RuntimeException error) {
            Log.warn("Alts: could not confirm the deny flags of @; not kicking: @", uuid, error.toString());
            return null;
        }
    }

    /** Writes the flag's audit note; returns whether it is stored. */
    private boolean appendAudit(Notice notice, Finding finding) {
        var details = AuditDetails.builder().build();
        details.extra = Map.of(
                "kind", AUDIT_KIND,
                "ban_id", Integer.toString(finding.banId()),
                "banned_uuid", finding.bannedUuid(),
                "rule", finding.rule().key,
                "action", finding.action().key,
                "signals", String.join(",", finding.signals()));
        try {
            AuditAppendResult result = audit.append(AuditAppendCommand.builder()
                    .action(AuditAction.NOTE)
                    .target(AuditTarget.builder().uuid(notice.uuid()).pid(notice.pid())
                            .nameSnapshot(notice.name()).build())
                    .actor(AuditActor.builder().type(AuditActorType.SYSTEM).id(AUDIT_ACTOR)
                            .nameSnapshot(AUDIT_ACTOR).serverId(settings.server()).build())
                    .origin(AuditOrigin.builder().channel(AuditOriginChannel.SYSTEM).source("xcore-plugin").build())
                    .reason("Looks like the account under ban B-" + finding.banId() + " (" + finding.rule().key + ")")
                    .details(details)
                    .build());
            if (!result.isSuccess()) {
                Log.warn("Alts: the audit note on @ was not saved; the flag waits for it: @", notice.uuid(),
                        result.getMessage().orElse("no reason given"));
                return false;
            }
            result.getRecord().ifPresent(record ->
                    network.post(ModerationProtocolMapper.toAuditAppended(record, settings.server())));
            return true;
        } catch (RuntimeException error) {
            Log.warn("Alts: the audit note on @ was not saved; the flag waits for it: @", notice.uuid(), error.toString());
            return false;
        }
    }

    /**
     * What the game thread does after a join.
     *
     * @param newDevice set when the account came from a device and address that are not known to be its own
     * @param links     what stays in memory while the player is online
     */
    public record Outcome(List<Notice> notices, @Nullable BanData denyBy, @Nullable NewDevice newDevice,
                          OnlineLinks.Links links) {
        static final Outcome NONE = new Outcome(List.of(), null, null, OnlineLinks.Links.NONE);

        public Outcome {
            notices = List.copyOf(notices);
        }
    }

    /** One thing staff hears about. */
    public record NewDevice(String name, @Nullable Integer pid) {
    }

    public record Notice(String uuid, String name, @Nullable Integer pid, String bannedName, @Nullable Integer bannedPid,
                         int banId, EvasionPolicy.Rule rule, Action action, List<String> signals) {
        public Notice {
            signals = List.copyOf(signals);
        }
    }
}
