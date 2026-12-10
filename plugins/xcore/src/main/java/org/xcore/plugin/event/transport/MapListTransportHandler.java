package org.xcore.plugin.event.transport;

import arc.util.Log;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.maps.Map;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.MapDataRepository;
import org.xcore.plugin.map.domain.MapKeys;
import org.xcore.plugin.model.MapData;
import org.xcore.plugin.model.MapDiscordUpload;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.service.map.MapCatalogService;
import org.xcore.plugin.service.map.MapEntities;
import org.xcore.plugin.service.network.MapsProtocolMapper;
import org.xcore.protocol.generated.messages.maps.MapsMessages.MapsListRequestV1;
import org.xcore.protocol.generated.shared.MapEntryV1;

import java.util.ArrayList;
import java.util.List;

import static mindustry.Vars.maps;
import static mindustry.Vars.state;

/** Answers maps.list with every installed custom map, its statistics and its attribution. */
@Singleton
@RequiredArgsConstructor
public class MapListTransportHandler {
    private final NetworkService network;
    private final TomlXcoreConfig config;
    private final MapCatalogService catalog;
    private final MapDataRepository mapDataRepository;
    private final Async async;
    private final MapEntities entities;

    /** A map plus the identity fields read from the engine, captured on the game thread. */
    private record MapIdentity(Map map, String fileName, String plainName, String author, MapDiscordUpload upload,
                               String contentHash) {
    }

    public void registerListeners() {
        // The map registry, the active ruleset and the engine's Map objects are all game
        // state, and NetworkService.subscribe invokes this on a redis-sub-* virtual thread.
        // The per-map repository lookups are MongoDB round trips, so only those run off
        // the game thread: the engine reads are snapshotted first and the protocol entries
        // are built last, both on the game thread.
        network.subscribe(MapsListRequestV1.class, request -> async.main(() -> {
            if (!request.server().equals(config.server.name)) return;

            String currentGameMode = state.rules.mode().name();
            var customMaps = maps.customMaps();
            var hashes = catalog.contentHashes();
            List<MapIdentity> snapshot = new ArrayList<>(customMaps.size);
            for (int i = 0; i < customMaps.size; i++) {
                Map map = customMaps.get(i);
                snapshot.add(new MapIdentity(map, map.file.name(), map.plainName(), map.author(), catalog.discordUploadFor(map),
                        hashes.get(map.file.name())));
            }

            async.supply(() -> {
                    List<MapData> persisted = new ArrayList<>(snapshot.size());
                    for (MapIdentity identity : snapshot) {
                        // One unreachable map must not cost the peer the whole list. A map
                        // with no persisted record already serialises as a null MapData, so
                        // a failed lookup produces the same answer a missing one does.
                        try {
                            MapData data = mapDataRepository
                                    .findByFileName(identity.fileName(), currentGameMode)
                                    .or(() -> mapDataRepository.find(identity.plainName(), identity.author(),
                                            currentGameMode, identity.fileName()))
                                    .orElse(null);
                            persisted.add(data);
                        } catch (RuntimeException lookupFailure) {
                            Log.err("[Maps] Lookup failed for map '@'; replying without its metadata",
                                    identity.plainName(), lookupFailure);
                            persisted.add(null);
                        }
                    }
                    return withMapTotals(snapshot, persisted, currentGameMode);
                })
                .thenMain((persisted, error) -> {
                    // thenMain completes exceptionally on a storage failure or a dispatch
                    // failure, and nobody observes that future. Swallowing it here would
                    // leave the peer waiting out its timeout with no answer and nothing in
                    // the log, which is the failure mode this handler is supposed to avoid.
                    // Fall back to entries built from the engine snapshot alone.
                    if (error != null) {
                        Log.err("[Maps] Map list lookup failed; replying with engine data only", error);
                        persisted = java.util.Collections.nCopies(snapshot.size(), (MapData) null);
                    }
                    List<MapEntryV1> mapsList = new ArrayList<>(snapshot.size());
                    for (int i = 0; i < snapshot.size(); i++) {
                        MapIdentity identity = snapshot.get(i);
                        mapsList.add(MapsProtocolMapper.toMapEntry(identity.map(), currentGameMode,
                                persisted.get(i), identity.upload(), identity.contentHash()));
                    }
                    network.respond(request,
                            MapsProtocolMapper.toMapsListResponse(request.server(), mapsList));
                });
        }));
    }

    /** Each file's record with the ratings of its whole map (all revisions and modes), when known. */
    private List<MapData> withMapTotals(List<MapIdentity> snapshot, List<MapData> persisted, String mode) {
        java.util.Map<String, MapEntities.Totals> totals;
        try {
            totals = entities.totals(snapshot.stream().map(MapIdentity::fileName).toList());
        } catch (RuntimeException failure) {
            Log.err("[Maps] Map totals lookup failed; listing each file's own record", failure);
            return persisted;
        }
        List<MapData> shown = new ArrayList<>(persisted.size());
        for (int i = 0; i < snapshot.size(); i++) {
            String fileName = snapshot.get(i).fileName();
            var map = MapKeys.named(fileName)
                    ? totals.get(MapKeys.lower(fileName)) : null;
            shown.add(MapEntities.withTotals(persisted.get(i), map, fileName, mode));
        }
        return shown;
    }
}
