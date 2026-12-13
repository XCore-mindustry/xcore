package org.xcore.plugin.service;

import com.google.gson.Gson;
import io.lettuce.core.RedisFuture;
import io.lettuce.core.SetArgs;
import io.lettuce.core.api.async.RedisAsyncCommands;
import io.lettuce.core.api.sync.RedisCommands;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.model.LeaderboardCursor;
import org.xcore.plugin.model.LeaderboardSlice;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.enums.TopCategory;
import org.xcore.plugin.service.network.RedisNetworkBackend;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TopMenuCacheServiceTest {

    @Test
    @DisplayName("count round trip uses versioned redis key")
    void countRoundTrip_usesVersionedRedisKey() {
        Map<String, String> store = new HashMap<>();
        RedisNetworkBackend backend = backend(redisCommands(store), asyncCommands(store));
        TopMenuCacheService service = new TopMenuCacheService(backend, new Gson(), config("mini-pvp"));

        assertThat(service.currentVersion()).isEqualTo(0L);
        assertThat(service.getTotalEntries(0L)).isNull();

        assertThat(service.putTotalEntriesAsync(0L, 42L).toCompletableFuture().join()).isTrue();
        assertThat(service.getTotalEntries(0L)).isEqualTo(42L);
    }

    @Test
    @DisplayName("invalidateAll bumps cache version and makes old entries stale")
    void invalidateAll_bumpsCacheVersionAndMakesOldEntriesStale() {
        Map<String, String> store = new HashMap<>();
        RedisNetworkBackend backend = backend(redisCommands(store), asyncCommands(store));
        TopMenuCacheService service = new TopMenuCacheService(backend, new Gson(), config("mini-pvp"));

        service.putTotalEntriesAsync(0L, 9L).toCompletableFuture().join();
        assertThat(service.getTotalEntries(0L)).isEqualTo(9L);

        service.invalidateAllAsync().toCompletableFuture().join();

        assertThat(service.currentVersion()).isEqualTo(1L);
        assertThat(service.getTotalEntries(0L)).isEqualTo(9L);
        assertThat(service.getTotalEntries(1L)).isNull();
    }

    @Test
    @DisplayName("slice round trip stores and restores cursor page payload")
    void sliceRoundTrip_storesAndRestoresCursorPagePayload() {
        Map<String, String> store = new HashMap<>();
        RedisNetworkBackend backend = backend(redisCommands(store), asyncCommands(store));
        TopMenuCacheService service = new TopMenuCacheService(backend, new Gson(), config("mini-pvp"));

        PlayerData player = new PlayerData("uuid-2", true);
        player.pid = 11;
        player.nickname = "PlayerTwo";

        LeaderboardCursor currentCursor = new LeaderboardCursor(1550, 0, 9);
        LeaderboardCursor nextCursor = new LeaderboardCursor(1499, 0, 11);
        LeaderboardSlice<PlayerData> slice = new LeaderboardSlice<>(List.of(player), true, nextCursor);

        assertThat(service.getTopSlice(1L, TopCategory.PLAYTIME, 10, currentCursor)).isNull();
        assertThat(service.putTopSliceAsync(1L, TopCategory.PLAYTIME, 10, currentCursor, slice).toCompletableFuture().join()).isTrue();

        LeaderboardSlice<PlayerData> restored = service.getTopSlice(1L, TopCategory.PLAYTIME, 10, currentCursor);
        assertThat(restored).isNotNull();
        assertThat(restored.items()).hasSize(1);
        assertThat(restored.items().getFirst().uuid).isEqualTo("uuid-2");
        assertThat(restored.hasNext()).isTrue();
        assertThat(restored.nextCursor()).isEqualTo(nextCursor);
    }

    @Test
    @DisplayName("l1 in-memory cache serves slice without redis roundtrip and invalidates on invalidateAll")
    void l1Cache_servesSliceWithoutRedisRoundtripAndInvalidatesOnInvalidateAll() {
        RedisCommands<String, String> commands = mock(RedisCommands.class);
        RedisNetworkBackend backend = backend(commands, asyncCommands(new HashMap<>()));
        TopMenuCacheService service = new TopMenuCacheService(backend, new Gson(), config("mini-pvp"));

        PlayerData player = new PlayerData("uuid-5", true);
        LeaderboardSlice<PlayerData> slice = new LeaderboardSlice<>(List.of(player), false, null);

        // Put populates L1 cache
        service.putTopSliceAsync(0L, TopCategory.HEXED, 10, null, slice);

        // Immediate subsequent get should return from L1 cache without calling Redis get!
        LeaderboardSlice<PlayerData> cached = service.getTopSlice(0L, TopCategory.HEXED, 10, null);
        assertThat(cached).isNotNull();
        assertThat(cached.items()).hasSize(1);
        org.mockito.Mockito.verify(commands, org.mockito.Mockito.never()).get(anyString());

        // Invalidation clears L1
        service.invalidateAllAsync().toCompletableFuture().join();
        // Now it must query backend (which returns null on mock)
        service.getTopSlice(0L, TopCategory.HEXED, 10, null);
        org.mockito.Mockito.verify(commands, org.mockito.Mockito.atLeastOnce()).get(anyString());
    }

    @SuppressWarnings("unchecked")
    private static RedisNetworkBackend backend(RedisCommands<String, String> commands,
                                               RedisAsyncCommands<String, String> asyncCommands) {
        RedisNetworkBackend backend = mock(RedisNetworkBackend.class);
        when(backend.withCommands(any(Function.class), any())).thenAnswer(invocation -> {
            Function<RedisCommands<String, String>, Object> operation = invocation.getArgument(0);
            return operation.apply(commands);
        });
        when(backend.withAsyncCommands(any(Function.class), any())).thenAnswer(invocation -> {
            Function<RedisAsyncCommands<String, String>, CompletionStage<Object>> operation = invocation.getArgument(0);
            return operation.apply(asyncCommands);
        });
        return backend;
    }

    @SuppressWarnings("unchecked")
    private static RedisAsyncCommands<String, String> asyncCommands(Map<String, String> store) {
        RedisAsyncCommands<String, String> commands = mock(RedisAsyncCommands.class);
        when(commands.incr(anyString())).thenAnswer(invocation -> {
            String key = invocation.getArgument(0);
            long next = Long.parseLong(store.getOrDefault(key, "0")) + 1;
            store.put(key, String.valueOf(next));
            return redisFuture(next);
        });
        when(commands.set(anyString(), anyString(), any(SetArgs.class))).thenAnswer(invocation -> {
            store.put(invocation.getArgument(0), invocation.getArgument(1));
            return redisFuture("OK");
        });
        return commands;
    }

    @SuppressWarnings("unchecked")
    private static <T> RedisFuture<T> redisFuture(T value) {
        RedisFuture<T> future = mock(RedisFuture.class);
        when(future.toCompletableFuture()).thenReturn(CompletableFuture.completedFuture(value));
        return future;
    }

    @SuppressWarnings("unchecked")
    private static RedisCommands<String, String> redisCommands(Map<String, String> store) {
        RedisCommands<String, String> commands = mock(RedisCommands.class);
        when(commands.get(anyString())).thenAnswer(invocation -> store.get(invocation.getArgument(0)));
        return commands;
    }

    private static TomlXcoreConfig config(String server) {
        TomlXcoreConfig config = new TomlXcoreConfig();
        config.server.name = server;
        return config;
    }
}
