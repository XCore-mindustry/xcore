package org.xcore.plugin.social.presence;

import arc.util.Log;
import io.lettuce.core.RedisFuture;
import io.lettuce.core.ScriptOutputType;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.xcore.plugin.service.network.RedisNetworkBackend;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;

/**
 * Presence as one Redis hash per player, {@code xcore:presence:<uuid>}, with the fields
 * {@code server}, {@code last}, {@code pid}, {@code since} and {@code vis}. An empty
 * {@code server} means the player left {@code last} and the entry is only lingering.
 */
@Singleton
@RequiredArgsConstructor
public class RedisPresenceStore implements PresenceStore {

    static final String KEY_PREFIX = "xcore:presence:";
    private static final long TIMEOUT_MILLIS = 500;

    /** Returns the server the player is on, or lingered on; an empty string when none. */
    static final String CLAIM_SCRIPT = """
            local current = redis.call('HGET', KEYS[1], 'server')
            local previous = ''
            if current and current ~= '' then previous = current
            else previous = redis.call('HGET', KEYS[1], 'last') or '' end
            redis.call('HSET', KEYS[1], 'server', ARGV[1], 'last', ARGV[1], 'pid', ARGV[2], 'since', ARGV[3], 'vis', ARGV[4])
            redis.call('EXPIRE', KEYS[1], ARGV[5])
            return previous
            """;

    static final String RELEASE_SCRIPT = """
            if redis.call('HGET', KEYS[1], 'server') ~= ARGV[1] then return 0 end
            redis.call('HSET', KEYS[1], 'server', '')
            redis.call('EXPIRE', KEYS[1], ARGV[2])
            return 1
            """;

    /** ARGV: server, ttl, then pid, since and visibility for each key in turn. */
    static final String REFRESH_SCRIPT = """
            local refreshed = 0
            for i, key in ipairs(KEYS) do
              local current = redis.call('HGET', key, 'server')
              if (not current) or current == '' or current == ARGV[1] then
                local o = 2 + (i - 1) * 3
                redis.call('HSET', key, 'server', ARGV[1], 'last', ARGV[1], 'pid', ARGV[o + 1], 'since', ARGV[o + 2], 'vis', ARGV[o + 3])
                redis.call('EXPIRE', key, ARGV[2])
                refreshed = refreshed + 1
              end
            end
            return refreshed
            """;

    private final RedisNetworkBackend backend;

    @Override
    public CompletionStage<String> claim(Presence presence) {
        return run(commands -> commands.<String>eval(CLAIM_SCRIPT, ScriptOutputType.VALUE,
                        new String[]{key(presence.uuid())},
                        presence.server(), String.valueOf(presence.pid()), String.valueOf(presence.since()),
                        presence.visibility().id(), String.valueOf(TTL_SECONDS)),
                null, "claim")
                .thenApply(previous -> previous == null || previous.isBlank() ? null : previous);
    }

    @Override
    public CompletionStage<Boolean> release(String uuid, String server) {
        return run(commands -> commands.<Long>eval(RELEASE_SCRIPT, ScriptOutputType.INTEGER,
                        new String[]{key(uuid)}, server, String.valueOf(LINGER_SECONDS)),
                0L, "release")
                .thenApply(released -> released != null && released > 0);
    }

    @Override
    public CompletionStage<Integer> refresh(List<Presence> presences) {
        if (presences.isEmpty()) return CompletableFuture.completedFuture(0);
        String server = presences.getFirst().server();
        String[] keys = new String[presences.size()];
        List<String> values = new ArrayList<>(2 + presences.size() * 3);
        values.add(server);
        values.add(String.valueOf(TTL_SECONDS));
        for (int i = 0; i < presences.size(); i++) {
            Presence presence = presences.get(i);
            keys[i] = key(presence.uuid());
            values.add(String.valueOf(presence.pid()));
            values.add(String.valueOf(presence.since()));
            values.add(presence.visibility().id());
        }
        return run(commands -> commands.<Long>eval(REFRESH_SCRIPT, ScriptOutputType.INTEGER, keys,
                        values.toArray(String[]::new)),
                0L, "refresh")
                .thenApply(count -> count == null ? 0 : count.intValue());
    }

    @Override
    public CompletionStage<Map<String, Presence>> find(Collection<String> uuids) {
        List<String> wanted = new ArrayList<>(new LinkedHashSet<>(uuids));
        if (wanted.isEmpty()) return CompletableFuture.completedFuture(Map.of());
        return backend.withAsyncCommands(commands -> {
            // Lettuce pipelines these on the shared connection, so a long list is one round trip.
            List<CompletableFuture<Map<String, String>>> reads = new ArrayList<>(wanted.size());
            for (String uuid : wanted) reads.add(commands.hgetall(key(uuid)).toCompletableFuture());
            return CompletableFuture.allOf(reads.toArray(CompletableFuture[]::new))
                    .orTimeout(TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)
                    .thenApply(ignored -> {
                        Map<String, Presence> found = new HashMap<>();
                        for (int i = 0; i < wanted.size(); i++) {
                            Presence presence = parse(wanted.get(i), reads.get(i).join());
                            if (presence != null) found.put(presence.uuid(), presence);
                        }
                        return found;
                    });
        }, Map.<String, Presence>of()).exceptionally(error -> {
            Log.warn("[Presence] Redis read failed: @", error.getMessage());
            return Map.of();
        });
    }

    static Presence parse(String uuid, Map<String, String> fields) {
        if (fields == null) return null;
        String server = fields.get("server");
        if (server == null || server.isBlank()) return null;
        return new Presence(uuid, parseInt(fields.get("pid")), server, parseLong(fields.get("since")),
                Visibility.parse(fields.get("vis")));
    }

    private <T> CompletionStage<T> run(java.util.function.Function<io.lettuce.core.api.async.RedisAsyncCommands<String, String>,
            RedisFuture<T>> command, T fallback, String operation) {
        return backend.withAsyncCommands(commands -> command.apply(commands).toCompletableFuture()
                        .orTimeout(TIMEOUT_MILLIS, TimeUnit.MILLISECONDS), fallback)
                .exceptionally(error -> {
                    Log.warn("[Presence] Redis @ failed: @", operation, error.getMessage());
                    return fallback;
                });
    }

    private static String key(String uuid) {
        return KEY_PREFIX + uuid;
    }

    private static int parseInt(String value) {
        try {
            return value == null ? 0 : Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static long parseLong(String value) {
        try {
            return value == null ? 0L : Long.parseLong(value);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }
}
