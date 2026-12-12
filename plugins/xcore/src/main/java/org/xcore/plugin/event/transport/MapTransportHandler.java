package org.xcore.plugin.event.transport;

import arc.util.Http;
import arc.util.Log;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.maps.Map;
import org.xcore.protocol.generated.messages.maps.MapsMessages.MapsLoadCommandV1;
import org.xcore.protocol.generated.messages.maps.MapsMessages.MapsRemoveRequestV1;
import org.xcore.protocol.generated.messages.maps.MapsMessages.MapsRestoreRequestV1;
import org.xcore.protocol.generated.messages.maps.MapsMessages.MapsRestoreResponseV1;
import org.xcore.protocol.generated.messages.maps.MapsMessages.MapsTrashListRequestV1;
import org.xcore.protocol.generated.messages.maps.MapsMessages.MapsTrashListResponseV1;
import org.xcore.protocol.generated.messages.maps.MapsRemoveResponseV1Status;
import org.xcore.protocol.generated.messages.maps.MapsRestoreResponseV1Status;
import org.xcore.protocol.generated.shared.MapFileSourceV1;
import org.xcore.protocol.generated.shared.MapUploadResultV1;
import org.xcore.protocol.generated.shared.MapUploadResultV1Status;
import org.xcore.protocol.generated.messages.maps.MapsMessages.MapsUploadRequestV1;
import org.xcore.protocol.generated.messages.maps.MapsMessages.MapsUploadResponseV1;
import org.xcore.plugin.database.repository.MapUploadRepository;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.database.repository.MapDataRepository;
import org.xcore.plugin.model.MapDiscordUpload;
import org.xcore.plugin.map.domain.MapContentHash;
import org.xcore.plugin.security.MapFileNameSanitizer;
import org.xcore.plugin.service.MapService;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.service.network.MapsProtocolMapper;
import org.xcore.plugin.service.map.MapCatalogService;
import org.xcore.plugin.service.map.MapTrash;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.concurrent.CompletionStage;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static mindustry.Vars.customMapDirectory;
import static mindustry.Vars.maps;
import static mindustry.Vars.state;
import static org.xcore.plugin.common.PLog.err;
import static org.xcore.plugin.common.PLog.info;

/** Changes the installed map files for the bot: maps.upload, maps.load, maps.remove, the map trash and maps.restore. */
@Singleton
@RequiredArgsConstructor
public class MapTransportHandler {

    private final NetworkService network;
    private final TomlXcoreConfig config;
    private final MapService mapService;
    private final MapCatalogService catalog;
    private final MapDataRepository mapDataRepository;
    private final Async async;
    private final MapUploadRepository uploadRepository;
    private final MapTrash trash;
    private final org.xcore.plugin.service.map.MapEntities entities;
    private final Object[] fileLocks = java.util.stream.IntStream.range(0, 64).mapToObj(i -> new Object()).toArray();
    private final ConcurrentHashMap<String, DownloadedMap> installations = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Integer> activeUploads = new ConcurrentHashMap<>();
    private final AtomicLong installationSequence = new AtomicLong();
    /** Accessed only on the game thread; storage writes for one file never overtake one another. */
    private final java.util.Map<String, CompletableFuture<Boolean>> pendingUploads = new java.util.HashMap<>();

    /** What an upload replaced: the earlier file's hash, and where it was kept. */
    private record Replaced(String contentHash, String trashId) {}

    private record DownloadedMap(String hash, long sequence) {}

    CompletableFuture<Boolean> enqueueDiscordUpload(
            String name, String fileName, String author, String mode, String hash, MapDiscordUpload upload,
            BooleanSupplier stillInstalled) {
        var previous = pendingUploads.getOrDefault(fileName, CompletableFuture.completedFuture(true));
        var write = previous.handle((ignored, error) -> null).thenCompose(ignored ->
                async.supply(() -> {
                    if (!stillInstalled.getAsBoolean() || !uploadRepository.save(fileName, hash, upload)) return false;
                    // Preserve the previous availability of votes for a newly installed map.
                    // Existing aliases/statistics are reused, never overwritten by attribution.
                    if (name != null && !name.isBlank()) {
                        try { mapDataRepository.findOrCreate(name, fileName, author, mode); }
                        catch (RuntimeException failure) { Log.err("[Maps] Could not initialize statistics for " + fileName, failure); }
                    }
                    // The file may now belong to another map (its post); relink in the background.
                    entities.refresh(fileName);
                    return true;
                }).future());
        pendingUploads.put(fileName, write);
        write.whenComplete((saved, error) -> async.main(() -> {
            pendingUploads.remove(fileName, write);
            var token = installations.get(fileName);
            if (token != null && token.hash() == null && !activeUploads.containsKey(fileName)) installations.remove(fileName, token);
            if (error != null) Log.err("[Maps] Could not persist Discord metadata for " + fileName, error);
            catalog.refreshAttribution();
        }));
        return write;
    }

    public void registerListeners() {
        network.subscribe(MapsRemoveRequestV1.class, request -> async.main(() -> {
            if (!request.server().equals(config.server.name)) return;

            // findMapByFileName reads the engine map registry and removeMap/reload write
            // it, so the whole decision belongs on the game thread. The only I/O is the copy
            // kept aside below (and hashing a file the catalog has not hashed yet): one small
            // file, on a rare admin action, in order with the removal it protects.
            var map = mapService.findMapByFileName(request.fileName());
            if (map == null) {
                network.respond(request, MapsProtocolMapper.toMapsRemoveResponse(request.server(), "Map file not found",
                        MapsRemoveResponseV1Status.NOT_FOUND, null, null));
                return;
            }
            String hash = installedHash(map);
            if (request.expectedContentHash() != null && !request.expectedContentHash().equalsIgnoreCase(hash)) {
                // Someone changed the file since the bot looked at it: remove nothing.
                network.respond(request, MapsProtocolMapper.toMapsRemoveResponse(request.server(),
                        "The installed file is not the one expected; nothing was removed",
                        MapsRemoveResponseV1Status.CONFLICT, hash, null));
                return;
            }
            // Pruning reads every kept entry's sidecar: it runs on a storage worker, not here.
            var kept = trash.keep(map.file, MapTrash.Reason.removed, map.plainName(), map.plainAuthor(),
                    catalog.discordUploadFor(map), false);
            async.supply(() -> {
                try {
                    trash.prune();
                } catch (RuntimeException failure) {
                    // As inside keep(): an old copy left over is no reason to fail the removal.
                    Log.warn("[Maps] Pruning the map trash failed: @", failure.toString());
                }
                return null;
            });
            String removedName = map.file.name();
            installations.put(removedName, new DownloadedMap(null, installationSequence.incrementAndGet()));
            enqueueDiscordUpload("", removedName, "", "", null, null,
                    () -> true); // Queue order, rather than a download token, defines this removal.
            catalog.clearAttribution();
            maps.removeMap(map);
            maps.reload();
            catalog.rebuildIdentityCatalogAsync();

            String result = "Successfully removed map " + map.plainName() + " (" + map.file.name() + ")";
            network.respond(request, MapsProtocolMapper.toMapsRemoveResponse(request.server(), result,
                    MapsRemoveResponseV1Status.REMOVED, hash, kept.map(MapTrash.Entry::trashId).orElse(null)));
            info("Removed map @", map.plainName());
        }));

        network.subscribe(MapsTrashListRequestV1.class, request -> {
            if (!config.server.name.equals(request.server())) return;
            async.supply(() -> trash.list().stream().limit(100).map(MapsProtocolMapper::toTrashEntry).toList())
                    .future().whenComplete((entries, error) -> {
                        if (error != null) network.respondError(request, "FAILED", "Map trash could not be read");
                        else network.respond(request, new MapsTrashListResponseV1(request.server(), entries));
                    });
        });
        network.subscribe(MapsRestoreRequestV1.class, this::restore);

        network.subscribe(MapsUploadRequestV1.class, request -> {
            if (!config.server.name.equals(request.server())) return;
            uploadFiles(request.files(), results -> network.respond(request, new MapsUploadResponseV1(request.server(), results)));
        });
        network.subscribe(MapsLoadCommandV1.class, command -> {
            if (!config.server.name.equals(command.server())) return;
            uploadFiles(command.files(), results -> info("Map upload results: @", results));
        });
    }

    private void uploadFiles(List<MapFileSourceV1> files, Consumer<List<MapUploadResultV1>> reply) {
        var results = new ConcurrentHashMap<String, MapUploadResultV1>();
        List<MapFileSourceV1> accepted = new ArrayList<>();
        var names = new java.util.HashSet<String>();
        for (var file : files) {
            try {
                MapFileNameSanitizer.requireSafeName(file.fileName());
                if (names.add(file.fileName())) accepted.add(file);
                else results.put(file.fileName(), outcome(file.fileName(), MapUploadResultV1Status.REJECTED, "Duplicate filename"));
            } catch (IllegalArgumentException unsafe) {
                results.put(file.fileName(), outcome(file.fileName(), MapUploadResultV1Status.REJECTED, "Unsafe filename"));
            }
        }
        accepted.removeIf(file -> results.containsKey(file.fileName()));
        for (var file : accepted) activeUploads.compute(file.fileName(), (key, count) -> count == null ? 1 : count + 1);
        Runnable respond = () -> {
            var ordered = files.stream().map(file -> results.get(file.fileName())).toList();
            try { reply.accept(ordered); }
            finally {
                for (var file : accepted) activeUploads.compute(file.fileName(), (key, count) -> {
                    if (count == null || count <= 1) { installations.remove(key); return null; }
                    return count - 1;
                });
            }
        };
        if (accepted.isEmpty()) { async.main(respond); return; }
        var downloaded = new ConcurrentHashMap<String, DownloadedMap>();
        var replaced = new ConcurrentHashMap<String, Replaced>();
        AtomicInteger completed = new AtomicInteger();
        Runnable finishIfDone = () -> {
            if (completed.incrementAndGet() != accepted.size()) return;
            async.main(() -> {
                CompletionStage<Void> catalogReady = CompletableFuture.completedFuture(null);
                if (!downloaded.isEmpty()) {
                    try {
                        maps.reload();
                        catalogReady = catalog.rebuildIdentityCatalogAsync();
                    } catch (RuntimeException reloadFailure) {
                        Log.err("[Maps] Map registry reload failed", reloadFailure);
                        for (var source : accepted) if (downloaded.containsKey(source.fileName()))
                            results.put(source.fileName(), outcome(source.fileName(), MapUploadResultV1Status.INVALID_MAP, "Map registry reload failed"));
                        respond.run();
                        return;
                    }
                }
                final var ready = catalogReady;
                var writes = new ArrayList<CompletableFuture<?>>();
                String mode = state.rules.mode().name();
                for (var source : accepted) {
                    DownloadedMap download = downloaded.get(source.fileName());
                    if (download == null) continue;
                    if (!download.equals(installations.get(source.fileName()))) {
                        results.put(source.fileName(), outcome(source.fileName(), MapUploadResultV1Status.SUPERSEDED, "Replaced by a newer upload"));
                        continue;
                    }
                    Map installed = mapService.findMapByFileName(source.fileName());
                    if (installed == null || installed.file == null || !source.fileName().equals(installed.file.name())) {
                        results.put(source.fileName(), outcome(source.fileName(), MapUploadResultV1Status.INVALID_MAP, "The server could not read this map"));
                        continue;
                    }
                    var write = enqueueDiscordUpload(installed.plainName(), source.fileName(), installed.author(), mode,
                            download.hash(), MapDiscordUpload.fromProtocol(source.discordUpload()),
                            () -> download.equals(installations.get(source.fileName())))
                            .handle((saved, error) -> {
                                var status = !download.equals(installations.get(source.fileName())) ? MapUploadResultV1Status.SUPERSEDED
                                        : error != null || !Boolean.TRUE.equals(saved) ? MapUploadResultV1Status.METADATA_FAILED
                                        : MapUploadResultV1Status.INSTALLED;
                                var earlier = replaced.get(source.fileName());
                                results.put(source.fileName(), new MapUploadResultV1(source.fileName(), status,
                                        status == MapUploadResultV1Status.METADATA_FAILED ? "Map installed, but attribution could not be saved" : null,
                                        status == MapUploadResultV1Status.SUPERSEDED ? null : download.hash(),
                                        earlier == null ? null : earlier.contentHash(),
                                        earlier == null ? null : earlier.trashId()));
                                return (Void) null;
                            });
                    writes.add(write);
                }
                CompletableFuture.allOf(writes.toArray(CompletableFuture[]::new))
                        .thenCompose(ignored -> ready)
                        .thenCompose(ignored -> catalog.refreshAttribution())
                        .whenComplete((ignored, error) -> async.main(respond));
            });
        };
        for (var file : accepted) {
            var finished = new AtomicBoolean();
            Runnable finishOne = () -> { if (finished.compareAndSet(false, true)) finishIfDone.run(); };
            try {
                Http.get(file.url()).timeout(30000)
                    .error(error -> {
                        Log.err("Failed to download map @", file.fileName(), error);
                        results.put(file.fileName(), outcome(file.fileName(), MapUploadResultV1Status.DOWNLOAD_FAILED, "Download failed"));
                        finishOne.run();
                    }).submit(response -> {
                        try {
                            byte[] bytes = response.getResult();
                            String hash = MapContentHash.digest(new java.io.ByteArrayInputStream(bytes)).asHex();
                            synchronized (lockFor(file.fileName())) {
                                var target = customMapDirectory.child(file.fileName());
                                byte[] current = target.exists() ? target.readBytes() : null;
                                String existing = current == null ? null : MapContentHash.ofContent(current).asHex();
                                if (Boolean.TRUE.equals(file.expectAbsent()) && existing != null
                                        || file.expectedContentHash() != null && !file.expectedContentHash().equalsIgnoreCase(existing)) {
                                    // The reviewer decided on what they saw; the server holds something else now.
                                    results.put(file.fileName(), outcome(file.fileName(), MapUploadResultV1Status.CONFLICT,
                                            existing == null ? "No installed file has this name" : "The installed file is not the one expected"));
                                    return;
                                }
                                if (existing != null && !existing.equals(hash)) {
                                    var entry = catalog.catalogEntry(file.fileName());
                                    // The bytes read above: keeping them does not read or hash the file again.
                                    var kept = trash.keep(file.fileName(), current, existing, MapTrash.Reason.replaced,
                                            entry == null ? null : entry.name(), entry == null ? null : entry.author(),
                                            catalog.discordUploadFor(file.fileName()), true);
                                    replaced.put(file.fileName(), new Replaced(existing, kept.map(MapTrash.Entry::trashId).orElse(null)));
                                }
                                target.writeBytes(bytes, false);
                                var token = new DownloadedMap(hash, installationSequence.incrementAndGet());
                                installations.put(file.fileName(), token);
                                downloaded.put(file.fileName(), token);
                            }
                        } catch (Exception failure) {
                            Log.err("Failed to save map @", file.fileName(), failure);
                            results.put(file.fileName(), outcome(file.fileName(), MapUploadResultV1Status.DOWNLOAD_FAILED, "Download or file write failed"));
                        } finally { finishOne.run(); }
                    });
            } catch (RuntimeException requestFailure) {
                results.put(file.fileName(), outcome(file.fileName(), MapUploadResultV1Status.DOWNLOAD_FAILED, "Could not start download"));
                finishOne.run();
            }
        }
    }

    /** Fixed stripes bound memory and keep disk I/O outside ConcurrentHashMap.compute. */
    private Object lockFor(String fileName) {
        return fileLocks[(fileName.hashCode() & 0x7fffffff) % fileLocks.length];
    }

    private static MapUploadResultV1 outcome(String fileName, MapUploadResultV1Status status, String detail) {
        return new MapUploadResultV1(fileName, status, detail, null, null, null);
    }

    /** The installed file's SHA-256: the catalog's, or read now while the catalog has not hashed it. */
    private String installedHash(Map map) {
        String hash = catalog.contentHashFor(map);
        if (hash != null || map.file == null || !map.file.exists()) return hash;
        return MapContentHash.ofContent(map.file.readBytes()).asHex();
    }

    private record Restored(MapTrash.Entry entry, String fileName) {}

    /** Puts a kept file back under a free name, with the attribution it had, then refreshes the catalog. */
    void restore(MapsRestoreRequestV1 request) {
        if (!config.server.name.equals(request.server())) return;
        async.supply(() -> {
            var entry = trash.find(request.trashId()).orElse(null);
            if (entry == null) return restoreAnswer(request, MapsRestoreResponseV1Status.NOT_FOUND, null, null, "Nothing is kept under this id");
            String target = request.fileName() != null ? request.fileName() : entry.fileName();
            try { MapFileNameSanitizer.requireSafeName(target); }
            catch (IllegalArgumentException unsafe) { return restoreAnswer(request, MapsRestoreResponseV1Status.FAILED, null, null, "Unsafe filename"); }
            byte[] bytes = trash.bytes(entry).orElse(null);
            if (bytes == null) return restoreAnswer(request, MapsRestoreResponseV1Status.FAILED, null, null, "The kept copy is damaged");
            synchronized (lockFor(target)) {
                var file = customMapDirectory.child(target);
                if (file.exists()) return restoreAnswer(request, MapsRestoreResponseV1Status.CONFLICT, target, null, target + " is taken");
                file.writeBytes(bytes, false);
            }
            return new Restored(entry, target);
        }).future().whenComplete((outcome, error) -> {
            if (error != null) {
                Log.err("[Maps] Restore failed", error);
                network.respondError(request, "FAILED", "Map restore failed");
            } else if (outcome instanceof MapsRestoreResponseV1 answer) {
                network.respond(request, answer);
            } else if (outcome instanceof Restored restored) {
                async.main(() -> finishRestore(request, restored));
            }
        });
    }

    private MapsRestoreResponseV1 restoreAnswer(MapsRestoreRequestV1 request, MapsRestoreResponseV1Status status, String fileName,
                                 String hash, String detail) {
        return new MapsRestoreResponseV1(request.server(), request.trashId(), status, fileName, hash, detail);
    }

    private void finishRestore(MapsRestoreRequestV1 request, Restored restored) {
        var entry = restored.entry();
        CompletionStage<Void> catalogReady;
        try {
            maps.reload();
            catalogReady = catalog.rebuildIdentityCatalogAsync();
        } catch (RuntimeException reloadFailure) {
            Log.err("[Maps] Map registry reload failed after a restore", reloadFailure);
            network.respond(request, restoreAnswer(request, MapsRestoreResponseV1Status.FAILED,
                    restored.fileName(), entry.contentHash(), "Map registry reload failed"));
            return;
        }
        Map installed = mapService.findMapByFileName(restored.fileName());
        if (installed == null) {
            // The engine did not load the file back. Take it out again, so the name stays free for
            // another try, and keep the copy in the trash, so nothing is lost.
            synchronized (lockFor(restored.fileName())) {
                customMapDirectory.child(restored.fileName()).delete();
            }
            network.respond(request, restoreAnswer(request, MapsRestoreResponseV1Status.FAILED,
                    restored.fileName(), entry.contentHash(), "The server could not read the restored map"));
            return;
        }
        String mode = state.rules.mode().name();
        CompletionStage<?> attribution = entry.upload() == null
                ? CompletableFuture.completedFuture(null)
                : enqueueDiscordUpload(installed.plainName(), restored.fileName(), installed.author(), mode,
                        entry.contentHash(), entry.upload(), () -> true);
        final var ready = catalogReady;
        attribution.thenCompose(ignored -> ready).whenComplete((ignored, error) -> {
            async.supply(() -> { trash.forget(entry.trashId()); return null; });
            network.respond(request, restoreAnswer(request, MapsRestoreResponseV1Status.RESTORED,
                    restored.fileName(), entry.contentHash(), null));
            info("Restored map @", restored.fileName());
        });
    }
}
