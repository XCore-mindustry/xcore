package org.xcore.plugin.service;

import arc.files.Fi;
import arc.struct.StringMap;
import com.ospx.flubundle.Bundle;
import mindustry.core.GameState;
import mindustry.game.EventType.GameOverEvent;
import mindustry.game.Team;
import mindustry.maps.Map;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.mockito.ArgumentCaptor;
import org.xcore.plugin.common.PluginState;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.DeferredStorageExecutor;
import org.xcore.plugin.concurrent.RealStorageExecutor;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.MapDataRepository;
import org.xcore.plugin.event.handler.GameLifecycleHandler;
import org.xcore.plugin.model.MapData;
import org.xcore.testkit.fixtures.HeadlessWorld;
import org.xcore.testkit.fixtures.junit.WithHeadlessWorld;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MapStatsServiceTest {

    @Test
    @DisplayName("registerCompletedGame updates aggregate map stats")
    void registerCompletedGameUpdatesAggregateStats() {
        var repository = mock(MapDataRepository.class);
        var map = new MapData("Hex", "hex.msav", "OldAuthor", "pvp");
        map.id = new ObjectId();
        map.setPlayedTimes(1);
        map.setPlayedTimesYear(1);
        map.setAverageGameTime(180_000);
        map.setMinimumGameTime(180_000);
        map.setMaximumGameTime(180_000);
        when(repository.findOrCreate("Hex", "hex.msav", "Author", "pvp"))
                .thenReturn(map);
        when(repository.registerGameStats(
                org.mockito.ArgumentMatchers.eq(map.id),
                org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyBoolean(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyDouble(),
                org.mockito.ArgumentMatchers.anyDouble()
        )).thenReturn(true);
        var storage = new DeferredStorageExecutor();
        var service = new MapStatsService(repository, new Async(storage.executor(), Runnable::run));

        service.registerCompletedGame("Hex", "hex.msav", "Author", "pvp", 300_000, true);

        // Nothing may wait for MongoDB on the calling thread, which is the game thread.
        verifyNoInteractions(repository);
        storage.runAll();
        assertThat(map.getPlayedTimes()).isEqualTo(2);
        assertThat(map.getPlayedTimesYear()).isEqualTo(2);
        assertThat(map.getAverageGameTime()).isEqualTo(240_000);
        assertThat(map.getMinimumGameTime()).isEqualTo(180_000);
        assertThat(map.getMaximumGameTime()).isEqualTo(300_000);
        assertThat(map.getPopularity()).isEqualTo(2.0);
        assertThat(map.getInterest()).isEqualTo(-2.0);

        var playedTimes = ArgumentCaptor.forClass(Long.class);
        verify(repository).registerGameStats(
                org.mockito.ArgumentMatchers.eq(map.id),
                org.mockito.ArgumentMatchers.eq(300_000L),
                org.mockito.ArgumentMatchers.eq(true),
                org.mockito.ArgumentMatchers.eq("Author"),
                org.mockito.ArgumentMatchers.eq("pvp"),
                playedTimes.capture(),
                org.mockito.ArgumentMatchers.eq(240_000L),
                org.mockito.ArgumentMatchers.eq(180_000L),
                org.mockito.ArgumentMatchers.eq(300_000L),
                org.mockito.ArgumentMatchers.eq(2),
                org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.eq(2.0),
                org.mockito.ArgumentMatchers.eq(-2.0)
        );
        assertThat(playedTimes.getValue()).isEqualTo(2L);
    }

    @Test
    @DisplayName("registerCompletedGame ignores short games")
    void registerCompletedGameIgnoresShortGames() {
        var repository = mock(MapDataRepository.class);
        var storage = new DeferredStorageExecutor();
        var service = new MapStatsService(repository, new Async(storage.executor(), Runnable::run));

        service.registerCompletedGame("Hex", "hex.msav", "Author", "pvp", 120_000, true);

        assertThat(storage.isIdle()).isTrue();
        verify(repository, never()).findOrCreate(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString()
        );
    }

    @Test
    @Timeout(20)
    @WithHeadlessWorld
    @DisplayName("game over does not wait for MongoDB, and the game is still counted when it answers")
    void gameOverReturnsWhileMongoIsBlocked(HeadlessWorld world) throws Exception {
        var storage = RealStorageExecutor.create();
        var mongoAnswers = new CountDownLatch(1);
        var repository = new StoredMap(() -> await(mongoAnswers, 10_000));
        var handler = new GameLifecycleHandler(mock(MatchStartService.class), mock(NetworkService.class),
                new TomlXcoreConfig(), mock(Bundle.class), new PluginState(), mock(GameDataService.class),
                new MapStatsService(repository.mock, new Async(storage, Runnable::run)));
        world.state().map = new Map(new Fi("arena.msav"), 1, 1, StringMap.of("name", "Arena", "author", "Author"), true);
        world.state().tick = 60 * 600;
        world.state().set(GameState.State.playing);
        try {
            handler.onGameOver(new GameOverEvent(Team.sharded));
            // The world changes right after a game over; the write must not look at it any more.
            world.state().map = null;
            world.state().tick = 0;

            assertThat(repository.plays()).isZero();
            mongoAnswers.countDown();
        } finally {
            storage.shutdown();
        }
        assertThat(repository.plays()).isEqualTo(1);
        verify(repository.mock).findOrCreate("Arena", "arena.msav", "Author", world.state().rules.mode().name());
    }

    @Test
    @DisplayName("two games ending in a row are both counted")
    void twoGamesInARowAreBothCounted() {
        var storage = RealStorageExecutor.create();
        // A lookup waits a moment for the other one to start: unserialized, both read the same record.
        var lookups = new CountDownLatch(2);
        var repository = new StoredMap(() -> {
            lookups.countDown();
            await(lookups, 300);
        });
        var service = new MapStatsService(repository.mock, new Async(storage, Runnable::run));

        service.registerCompletedGame("Arena", "arena.msav", "Author", "pvp", 300_000, true);
        service.registerCompletedGame("Arena", "arena.msav", "Author", "pvp", 500_000, false);
        storage.shutdown();

        assertThat(repository.plays()).isEqualTo(2);
        assertThat(repository.stored.averageGameTime).isEqualTo(400_000);
    }

    @Test
    @Timeout(20)
    @DisplayName("shutdown waits for a game that is still being written")
    void drainWaitsForAnUnfinishedWrite() throws Exception {
        var storage = RealStorageExecutor.create();
        var lookedUp = new CountDownLatch(1);
        var mongoAnswers = new CountDownLatch(1);
        var repository = new StoredMap(() -> {
            lookedUp.countDown();
            await(mongoAnswers, 9_000);
        });
        var service = new MapStatsService(repository.mock, new Async(storage, Runnable::run));
        try {
            service.registerCompletedGame("Arena", "arena.msav", "Author", "pvp", 300_000, true);
            assertThat(lookedUp.await(5, TimeUnit.SECONDS)).isTrue();

            var drained = CompletableFuture.supplyAsync(() -> {
                service.drain();
                return repository.plays();
            });
            assertThatThrownBy(() -> drained.get(200, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
            mongoAnswers.countDown();

            assertThat(drained.get(5, TimeUnit.SECONDS)).isEqualTo(1);
        } finally {
            storage.shutdown();
        }
    }

    @Test
    @DisplayName("a storage executor that takes no more work does not fail the game over")
    void aRejectedWriteDoesNotThrow() {
        var storage = RealStorageExecutor.create();
        storage.shutdown();
        var repository = mock(MapDataRepository.class);
        var service = new MapStatsService(repository, new Async(storage, Runnable::run));

        assertThatCode(() -> service.registerCompletedGame("Arena", "arena.msav", "Author", "pvp", 300_000, true))
                .doesNotThrowAnyException();

        verifyNoInteractions(repository);
    }

    private static void await(CountDownLatch latch, long millis) {
        try {
            latch.await(millis, TimeUnit.MILLISECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    /** One stored record. Every lookup reads a copy, as from MongoDB, and returns it after {@code delay}. */
    private static final class StoredMap {
        final MapDataRepository mock = mock(MapDataRepository.class);
        volatile MapData stored = new MapData("Arena", "arena.msav", "Author", "pvp");

        StoredMap(Runnable delay) {
            stored.id = new ObjectId();
            when(mock.findOrCreate(anyString(), anyString(), anyString(), anyString())).thenAnswer(invocation -> {
                var copy = new MapData("Arena", "arena.msav", "Author", "pvp");
                copy.id = stored.id;
                copy.playedTimes = stored.playedTimes;
                copy.averageGameTime = stored.averageGameTime;
                delay.run();
                return copy;
            });
            when(mock.registerGameStats(any(), anyLong(), anyBoolean(), anyString(), anyString(), anyLong(), anyLong(),
                    anyLong(), anyLong(), anyInt(), anyLong(), anyDouble(), anyDouble())).thenAnswer(invocation -> {
                var written = new MapData("Arena", "arena.msav", "Author", "pvp");
                written.id = stored.id;
                written.playedTimes = invocation.getArgument(5);
                written.averageGameTime = invocation.getArgument(6);
                stored = written;
                return true;
            });
        }

        long plays() {
            return stored.playedTimes;
        }
    }
}
