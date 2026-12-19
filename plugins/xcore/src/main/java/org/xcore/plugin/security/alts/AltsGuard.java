package org.xcore.plugin.security.alts;

import arc.util.Log;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.database.repository.BanDataRepository;
import org.xcore.plugin.metrics.MetricsService;
import org.xcore.plugin.metrics.Tags;
import org.xcore.plugin.metrics.XcoreMetrics;
import org.xcore.plugin.model.BanData;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The ledger's part of the handshake, called by {@code BanCheck}. Each call is a few indexed reads
 * or one write; {@code BanCheck} still runs them under its own short deadline.
 */
@Singleton
@RequiredArgsConstructor
public class AltsGuard {
    private final AltsSettings settings;
    private final AltsStore store;
    private final BanDataRepository bans;
    private final ConnectionRepository connections;
    private final IdentityKeys keys;
    private final MetricsService metrics;

    /** Whether flags keep accounts out on this server right now. */
    public boolean enforcing() {
        return settings.enforcing();
    }

    /**
     * The ban that keeps a flagged account out: the root ban of one of its deny flags, while that
     * ban holds. {@code null} when the account may join or the server does not enforce. Blocking;
     * each database read gives up after {@code timeout}, so a stalled one frees its thread.
     */
    public @Nullable BanData heldBy(String uuid, Duration timeout) {
        if (!settings.enforcing()) return null;
        List<AltsStore.Flag> flags = store.denyFlagsOf(uuid, timeout);
        if (flags.isEmpty()) return null;
        Map<Integer, BanData> active = new HashMap<>();
        for (BanData ban : bans.activeByBanIds(flags.stream().map(AltsStore.Flag::banId).toList(), timeout)) {
            if (ban.banId != null && !ban.expired()) active.putIfAbsent(ban.banId, ban);
        }
        for (AltsStore.Flag flag : flags) {
            BanData ban = active.get(flag.banId());
            if (ban != null) return ban;
        }
        return null;
    }

    /**
     * Writes down a connection a ban refused: its current address and device are exactly what the
     * next account of that player will share. Blocking; never throws.
     */
    public void recordRefused(String uuid, @Nullable String usid, @Nullable String ip, String name) {
        if (!settings.enabled()) return;
        Sighting sighting = new Sighting(uuid, usid, ip, name, settings.server(), Instant.now(), Sighting.Via.BAN_DENIED, Set.of());
        try {
            boolean inserted = connections.record(sighting, keys.of(sighting.usid(), sighting.ip()));
            metrics.increment(XcoreMetrics.ALTS_SIGHTINGS_TOTAL,
                    Tags.of("via", sighting.via().key, "result", inserted ? "new" : "seen"));
        } catch (RuntimeException error) {
            metrics.increment(XcoreMetrics.ALTS_SIGHTINGS_TOTAL, Tags.of("via", sighting.via().key, "result", "error"));
            Log.warn("Alts: could not record the refused connection of @: @", sighting.uuid(), error.toString());
        }
    }
}
