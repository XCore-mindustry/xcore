package org.xcore.plugin.service.map;

import io.avaje.inject.PostConstruct;
import io.avaje.inject.PreDestroy;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.game.EventType;
import mindustry.maps.Map;
import org.xcore.plugin.common.PLog;
import org.xcore.plugin.concurrent.MainThreadDispatcher;
import org.xcore.plugin.database.repository.MapDataRepository;
import org.xcore.plugin.database.repository.MapUploadRepository;
import org.xcore.plugin.event.EventSubscriptions;
import org.xcore.plugin.model.MapDiscordUpload;
import org.xcore.plugin.service.MapService;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.startup.ShutdownOrder;
import org.xcore.plugin.ui.menu.map.MapUploadText;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.atomic.AtomicLong;

import static com.ospx.flubundle.Bundle.args;
import static mindustry.Vars.maps;
import static mindustry.Vars.state;

/**
 * Keeps the identity catalog of installed map files (name, author, content hash) and their
 * Discord upload attribution in step with the files on disk. All lookups read immutable snapshots.
 */
@Singleton
@RequiredArgsConstructor
public class MapCatalogService {
    private final EventSubscriptions subscriptions = new EventSubscriptions();

    private final MapService mapService;
    private final MapDataRepository mapDataRepository;
    private final SessionService sessionService;
    private final MapIdentityCatalog identityCatalog;
    private final MapUploadRepository uploadRepository;

    private volatile java.util.Map<String, MapDiscordUpload> uploads = java.util.Map.of();
    private final AtomicLong uploadRevision = new AtomicLong();
    private final AtomicLong catalogRevision = new AtomicLong();
    private volatile boolean catalogRebuilding;
    private volatile CompletionStage<Void> catalogReady = CompletableFuture.completedFuture(null);

    @PostConstruct
    public void registerCatalogTriggers() {
        subscriptions.on(EventType.ServerLoadEvent.class, ignored -> rebuildIdentityCatalogAsync());
        subscriptions.on(EventType.WorldLoadEvent.class, ignored -> {
            var current = state.map;
            // Loading a world does not change the map files; preserve the verified cache.
            (catalogRebuilding ? catalogReady : refreshAttribution()).whenComplete((result, failure) ->
                    MainThreadDispatcher.mindustry().execute(() -> {
                        if (failure == null && state.map == current) announceMapCreator(current);
                    }));
        });
    }

    /** Rebuilds the identity catalog from live engine maps; metadata is captured on the calling thread. */
    public CompletionStage<Void> rebuildIdentityCatalogAsync() {
        rememberInstalledCustomMaps();
        var sources = new ArrayList<MapIdentityCatalog.Source>();
        for (Map map : mapService.getAvailableMaps()) {
            if (map.file == null) continue;
            sources.add(new MapIdentityCatalog.Source(
                    map.file.name(), map.plainName(), map.plainAuthor(), map.width, map.height, map.file::read));
        }
        long revision = catalogRevision.incrementAndGet();
        catalogRebuilding = true;
        clearAttribution();
        var ready = identityCatalog.rebuild(sources).thenCompose(rebuilt -> {
            if (revision != catalogRevision.get()) return CompletableFuture.<Void>completedFuture(null);
            catalogRebuilding = false;
            return Boolean.TRUE.equals(rebuilt) ? refreshAttribution() : CompletableFuture.<Void>completedFuture(null);
        }).whenComplete((result, failure) -> {
            if (failure != null && revision == catalogRevision.get()) {
                catalogRebuilding = false;
                clearAttribution();
                PLog.warn("Map catalog rebuild failed: @", failure.toString());
            }
        });
        catalogReady = ready;
        return ready;
    }

    /** Which custom map files are installed, for lookups off the game thread (no disk reads there). */
    private void rememberInstalledCustomMaps() {
        var names = new ArrayList<String>();
        for (Map map : maps.customMaps()) {
            if (map.file != null) names.add(map.file.name());
        }
        mapDataRepository.installedCustomMaps(names);
    }

    public void clearAttribution() {
        uploadRevision.incrementAndGet();
        uploads = java.util.Map.of();
    }

    public CompletionStage<Void> refreshAttribution() {
        if (catalogRebuilding) return CompletableFuture.completedFuture(null);
        long revision = uploadRevision.incrementAndGet();
        var snapshot = identityCatalog.snapshot();
        return uploadRepository.snapshotAsync(snapshot.entries()).handle((result, failure) -> {
            if (failure != null) PLog.warn("Map attribution refresh failed: @", failure.toString());
            else if (!catalogRebuilding && revision == uploadRevision.get()
                    && snapshot.generation() == identityCatalog.snapshot().generation()) uploads = result;
            return (Void) null;
        });
    }

    /** In-memory lookup only; safe on the game thread and independent of a statistics alias. */
    public MapDiscordUpload discordUploadFor(Map map) {
        return map == null || map.file == null ? null : uploads.get(map.file.name());
    }

    /** The same lookup by file name; safe on any thread, as it reads an immutable snapshot. */
    public MapDiscordUpload discordUploadFor(String fileName) {
        return fileName == null ? null : uploads.get(fileName);
    }

    /** The catalog's entry for a file (name, author, hash), or null; safe on any thread. */
    public MapIdentityCatalog.Entry catalogEntry(String fileName) {
        if (fileName == null) return null;
        for (var entry : identityCatalog.snapshot().entries()) if (fileName.equals(entry.fileName())) return entry;
        return null;
    }

    /**
     * The SHA-256 of the map's file as the identity catalog last hashed it, lower-case hex, or
     * {@code null} before the catalog has hashed it.
     */
    public String contentHashFor(Map map) {
        return map == null || map.file == null ? null : contentHashes().get(map.file.name());
    }

    /**
     * Every hashed map's SHA-256 by file name, from one catalog snapshot, so a whole listing
     * looks each map up once instead of scanning the catalog per map.
     */
    public java.util.Map<String, String> contentHashes() {
        var entries = identityCatalog.snapshot().entries();
        java.util.Map<String, String> hashes = new HashMap<>(entries.size() * 2);
        for (var entry : entries) {
            if (entry.hash() != null) hashes.putIfAbsent(entry.fileName(), entry.hash().asHex());
        }
        return hashes;
    }

    private void announceMapCreator(Map map) {
        var upload = discordUploadFor(map);
        if (upload == null || upload.creatorDiscordId == null) return;
        mindustry.gen.Groups.player.each(player -> {
            var session = sessionService.get(player.uuid());
            if (session != null) session.locale().send("map-upload-current-creator", args("map", map.name(),
                    "creator", MapUploadText.creator(session.locale(), upload)));
        });
    }

    @PreDestroy(priority = ShutdownOrder.STOP_PRODUCERS)
    public void shutdownEventSubscriptions() {
        subscriptions.close();
    }
}
