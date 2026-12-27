package org.xcore.plugin.service;

import arc.util.Log;
import io.avaje.inject.PreDestroy;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.database.repository.MapDataRepository;
import org.xcore.plugin.model.MapData;
import org.xcore.plugin.startup.ShutdownOrder;

import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;

@Singleton
@RequiredArgsConstructor
public class MapStatsService {

    private static final long MIN_COUNTED_DURATION_MILLIS = 120_000L;
    private static final long DRAIN_SECONDS = 10;
    private static final long RETRY_MILLIS = 1_000;

    private final MapDataRepository mapDataRepository;
    private final Async async;
    /** The record is read, changed and written back: two games in a row must not both start from the same one. */
    private final Object writeLock = new Object();
    /** Completes when every write so far has; never fails. Replaced on the game thread, read at shutdown. */
    private volatile CompletableFuture<Void> writes = CompletableFuture.completedFuture(null);
    private volatile boolean stopped;

    /** Write-behind: the game thread does not wait for MongoDB, and a failure is only logged. */
    public void registerCompletedGame(String mapName,
                                      String fileName,
                                      String author,
                                      String modeName,
                                      long durationMillis,
                                      boolean isWin) {
        if (durationMillis <= MIN_COUNTED_DURATION_MILLIS) {
            return;
        }
        if (mapName == null || fileName == null || author == null || modeName == null) {
            return;
        }

        var write = store(() -> write(mapName, fileName, author, modeName, durationMillis, isWin)).handle((updated, error) -> {
                    if (error != null) Log.err("Failed to update map stats", error);
                    else if (updated) Log.info("Map stats updated for '@'", mapName);
                    return null;
                });
        writes = CompletableFuture.allOf(writes, write);
    }

    /** Tries again while storage takes no more work, as when MongoDB stalls. Nothing was written then, so nothing counts twice. */
    private CompletableFuture<Boolean> store(Callable<Boolean> write) {
        return async.supply(write).future().exceptionallyCompose(error -> {
            Throwable cause = error instanceof CompletionException ? error.getCause() : error;
            if (stopped || !(cause instanceof RejectedExecutionException)) return CompletableFuture.failedFuture(cause);
            var later = CompletableFuture.delayedExecutor(RETRY_MILLIS, TimeUnit.MILLISECONDS);
            return CompletableFuture.supplyAsync(() -> store(write), later).thenCompose(Function.identity());
        });
    }

    /** A server that restarts right after its game still counts it. Runs after the match writes, which matter more. */
    @PreDestroy(priority = ShutdownOrder.DRAIN_WRITES + 1)
    public void drain() {
        try {
            writes.get(DRAIN_SECONDS, TimeUnit.SECONDS);
        } catch (TimeoutException | ExecutionException unsaved) {
            Log.err("Map stats of the last game were not saved before shutdown", unsaved);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } finally {
            stopped = true;
        }
    }

    private boolean write(String mapName, String fileName, String author, String modeName,
                          long durationMillis, boolean isWin) {
        synchronized (writeLock) {
            MapData stats = mapDataRepository.findOrCreate(mapName, fileName, author, modeName);
            stats.registerGame(durationMillis, isWin, modeName, author);
            return mapDataRepository.registerGameStats(stats, MapData.popularityGain(isWin), -MapData.interestLoss(isWin));
        }
    }
}
