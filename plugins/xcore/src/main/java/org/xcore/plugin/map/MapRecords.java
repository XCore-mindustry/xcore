package org.xcore.plugin.map;

import arc.util.Log;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.database.repository.MapDataRepository;
import org.xcore.plugin.model.MapData;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

/** Game-thread view of round-start ratings and event maps added since that read. */
@Singleton
@RequiredArgsConstructor
public class MapRecords {
    private final MapDataRepository maps;
    private final Async async;
    private List<MapData> ratings = List.of();
    private final HashMap<ObjectId, MapData> added = new HashMap<>();
    private final HashSet<ObjectId> loading = new HashSet<>();
    private long generation;

    void refresh() {
        long request = ++generation;
        async.supply(maps::findAll).thenMain((found, error) -> {
            if (request != generation) return;
            if (error != null) {
                Log.err("Cannot read map records for rotation, keeping the previous ratings", error);
                return;
            }
            ratings = found;
            for (var record : found) added.remove(record.id);
        });
    }

    List<MapData> ratings() {
        return ratings;
    }

    /** A miss starts one lookup. Until it answers the selector can still use its fallback. */
    public MapData record(ObjectId id) {
        if (id == null) return null;
        for (MapData record : ratings) {
            if (id.equals(record.id)) return record;
        }
        if (!added.containsKey(id) && loading.add(id)) {
            async.supply(() -> maps.findById(id)).thenMain((found, error) -> {
                loading.remove(id);
                if (error != null) Log.err("Cannot load event map " + id, error);
                else if (found != null) added.put(id, found);
            });
        }
        return added.get(id);
    }
}
