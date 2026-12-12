package org.xcore.plugin.service;

import arc.util.Nullable;
import jakarta.inject.Inject;
import jakarta.inject.Provider;
import jakarta.inject.Singleton;
import mindustry.gen.Player;
import org.xcore.plugin.database.repository.MuteDataRepository;
import org.xcore.plugin.model.MuteData;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.ConcurrentHashMap;

@Singleton
public class SecurityService {

    static final long UNMUTED_CACHE_TTL_MS = 30_000L;

    private final MuteDataRepository muteDataRepository;
    private final Provider<SessionService> sessionService;
    private final Map<String, CachedMute> muteCache = new ConcurrentHashMap<>();

    @Inject
    public SecurityService(MuteDataRepository muteDataRepository, Provider<SessionService> sessionService) {
        this.muteDataRepository = muteDataRepository;
        this.sessionService = sessionService;
    }

    public record MuteCheckResult(boolean muted, @Nullable MuteData muteData, Duration remaining) {}

    private static final MuteCheckResult ALLOWED = new MuteCheckResult(false, null, Duration.ZERO);
    // Synchronous guards cannot defer a chat message. Never authorize from an unknown or stale result.
    private static final MuteCheckResult PENDING = new MuteCheckResult(true, null, Duration.ZERO);

    public MuteCheckResult checkMute(Player player) {
        if (player == null || player.uuid() == null || player.uuid().isBlank()) return ALLOWED;
        String uuid = player.uuid();
        preload(uuid);
        CachedMute cached = muteCache.get(uuid);
        if (cached == null) return PENDING;
        if (cached.data == null) {
            return System.currentTimeMillis() - cached.cachedAt < UNMUTED_CACHE_TTL_MS ? ALLOWED : PENDING;
        }
        if (cached.data.expired()) return expire(uuid, cached) ? ALLOWED : PENDING;
        Instant end = cached.data.expireDate;
        return new MuteCheckResult(true, cached.data, end == null ? Duration.ZERO : Duration.between(Instant.now(), end));
    }

    void preload(String uuid) {
        if (uuid == null || uuid.isBlank()) return;
        var entry = muteCache.computeIfAbsent(uuid, ignored -> new CachedMute(null, 0));
        if (entry.data != null) {
            if (entry.data.expired()) expire(uuid, entry);
            return;
        }
        // Refresh online players before the 30-second negative result expires.
        if (System.currentTimeMillis() - entry.cachedAt < 20_000 || !entry.loading.compareAndSet(false, true)) return;
        try {
            muteDataRepository.findByUuidAsync(uuid).whenComplete((mute, error) -> {
                if (error != null) {
                    entry.loading.set(false);
                    arc.util.Log.warn("Could not load mute for @: @", uuid, error.getMessage());
                    return;
                }
                // A moderator action or disconnect replaces/removes the entry while Mongo is reading.
                var loaded = new CachedMute(mute, System.currentTimeMillis());
                if (muteCache.replace(uuid, entry, loaded) && mute != null && mute.expired()) expire(uuid, loaded);
            });
        } catch (RuntimeException error) {
            entry.loading.set(false);
            arc.util.Log.warn("Could not start mute lookup for @: @", uuid, error.getMessage());
        }
    }

    private boolean expire(String uuid, CachedMute cached) {
        if (muteCache.replace(uuid, cached, new CachedMute(null, System.currentTimeMillis()))) {
            muteDataRepository.deleteExpiredAsync(uuid, cached.data.expireDate);
            return true;
        }
        return false;
    }

    public void setMuted(String uuid, MuteData muteData) {
        if (uuid != null && !uuid.isBlank()) {
            muteCache.put(uuid, new CachedMute(muteData, System.currentTimeMillis()));
        }
    }

    public void clearMute(String uuid) {
        if (uuid != null && !uuid.isBlank()) {
            muteCache.put(uuid, new CachedMute(null, System.currentTimeMillis()));
        }
    }

    public void invalidateMute(String uuid) {
        if (uuid != null && !uuid.isBlank()) {
            muteCache.remove(uuid);
        }
    }

    public boolean isMuted(Player player) {
        return checkMute(player).muted();
    }

    public boolean checkAndNotifyMuted(Player player) {
        var result = checkMute(player);
        if (!result.muted()) return false;
        Session session = sessionService.get().get(player);
        if (session != null && session.data != null) {
            if (result.muteData() == null) session.locale().send("error-processing-request");
            else session.locale().send("you-are-muted", muteMessageArgs(result.muteData().adminName, result.muteData().reason, result.remaining()));
        }
        return true;
    }

    public static Map<String, Object> muteMessageArgs(String adminName, String reason, Duration duration) {
        return Map.of(
                "adminName", adminName,
                "reason", reason,
                "duration", Math.max(0, duration.toSeconds())
        );
    }

    private static final class CachedMute {
        final MuteData data;
        final long cachedAt;
        final AtomicBoolean loading = new AtomicBoolean();

        CachedMute(@Nullable MuteData data, long cachedAt) {
            this.data = data;
            this.cachedAt = cachedAt;
        }
    }
}
