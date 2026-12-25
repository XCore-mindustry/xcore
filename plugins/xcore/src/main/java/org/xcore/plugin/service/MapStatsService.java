package org.xcore.plugin.service;

import arc.util.Log;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.database.repository.MapDataRepository;
import org.xcore.plugin.model.MapData;

@Singleton
@RequiredArgsConstructor
public class MapStatsService {

    private static final long MIN_COUNTED_DURATION_MILLIS = 120_000L;

    private final MapDataRepository mapDataRepository;
    private final Async async;
    /** The record is read, changed and written back: two games in a row must not both start from the same one. */
    private final Object writeLock = new Object();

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

        async.supply(() -> write(mapName, fileName, author, modeName, durationMillis, isWin))
                .future().whenComplete((updated, error) -> {
                    if (error != null) Log.err("Failed to update map stats", error);
                    else if (updated) Log.info("Map stats updated for '@'", mapName);
                });
    }

    private boolean write(String mapName, String fileName, String author, String modeName,
                          long durationMillis, boolean isWin) {
        synchronized (writeLock) {
            MapData stats = mapDataRepository.findOrCreate(mapName, fileName, author, modeName);
            stats.registerGame(durationMillis, isWin, modeName, author);
            return mapDataRepository.registerGameStats(
                    stats.id,
                    durationMillis,
                    isWin,
                    author,
                    modeName,
                    stats.playedTimes,
                    stats.averageGameTime,
                    stats.minimumGameTime,
                    stats.maximumGameTime,
                    stats.playedTimesYear,
                    stats.lastPlayedTime,
                    stats.popularity,
                    stats.interest
            );
        }
    }
}
