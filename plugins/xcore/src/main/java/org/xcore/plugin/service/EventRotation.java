package org.xcore.plugin.service;

import arc.util.Log;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.xcore.plugin.common.PLog;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.EventDataRepository;
import org.xcore.plugin.map.MapRecords;
import org.xcore.plugin.model.EventData;
import org.xcore.plugin.session.SessionService;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

import static com.ospx.flubundle.Bundle.args;

/** Game-thread state. Publish changes immediately and persist in the order they were made. */
@Singleton
@RequiredArgsConstructor
public class EventRotation {
    private final EventDataRepository events;
    private final MapRecords maps;
    private final Async async;
    private final SessionService sessions;
    private final TomlXcoreConfig config;

    private record Snapshot(EventData active, List<EventData> scheduled) {}
    // Catalog and match lookups on storage threads also need to see uncommitted changes.
    // Once published, the active event belongs to the snapshot and is never mutated.
    private volatile Snapshot snapshot;
    private long revision;
    private boolean refreshing;
    private CompletableFuture<Void> writes = CompletableFuture.completedFuture(null);

    public boolean loaded() {
        return snapshot != null;
    }

    public EventData active() {
        var current = snapshot;
        return current == null ? null : current.active();
    }

    /** Storage threads only. A match or menu can open before the first refresh. */
    public EventData activeForStorage() {
        var current = snapshot;
        return current == null ? events.findActive().orElse(null) : current.active();
    }

    public EventData activeForRotation() {
        var event = active();
        if (event != null && event.isTemporary && event.plannedEndTime > 0
                && System.currentTimeMillis() > event.plannedEndTime) {
            finish();
            PLog.info("Event '@' finished by timer.", event.name);
            sessions.broadcast("event-end", args("name", event.name));
            return null;
        }
        return event;
    }

    /** Events whose start time has come, earliest first. The map of one may be missing, so there can be several. */
    public List<EventData> due() {
        long now = System.currentTimeMillis();
        return scheduled().stream().filter(event -> event.plannedStartTime <= now).toList();
    }

    private List<EventData> scheduled() {
        var current = snapshot;
        return current == null ? List.of() : current.scheduled();
    }

    /** Called by the storage thread after the editor saved a map or changed the schedule. */
    void scheduleChanged() {
        async.main(() -> {
            if (refreshing && writes.isDone()) revision++;
            refresh();
        });
    }

    public void refresh() {
        if (refreshing || !writes.isDone()) return;
        if (!"event".equals(config.server.name)) {
            // Nothing refreshes a snapshot on the other servers, so once written they read the store again.
            snapshot = null;
            return;
        }
        refreshing = true;
        long requested = revision;
        async.supply(() -> new Snapshot(events.findActive().orElse(null),
                events.findScheduled())).thenMain((found, error) -> {
            refreshing = false;
            if (requested != revision) {
                refresh();
                return;
            }
            if (error != null) {
                Log.err("Cannot refresh the event rotation", error);
                return;
            }
            snapshot = found;
            if (found.active() != null) maps.record(found.active().map);
            for (var event : found.scheduled()) maps.record(event.map);
        });
    }

    public void activate(EventData event) {
        var id = java.util.Objects.requireNonNull(event.id, "event id");
        event.isActive = true;
        event.isFinished = false;
        long now = System.currentTimeMillis();
        event.startTime = now;
        event.endTime = 0;
        // Do not share the voter's mutable menu object with readers on other threads.
        var active = EventData.builder().id(id).name(event.name).map(event.map)
                .isActive(true).startTime(now).isTemporary(event.isTemporary)
                .plannedEndTime(event.plannedEndTime).build();
        snapshot = new Snapshot(active, scheduled().stream().filter(other -> !id.equals(other.id)).toList());
        maps.record(event.map);
        persist(() -> events.activateEvent(id, now));
    }

    public CompletionStage<Void> finish() {
        snapshot = new Snapshot(null, scheduled());
        long now = System.currentTimeMillis();
        return persist(() -> events.finishActiveEvent(now));
    }

    private CompletionStage<Void> persist(Runnable change) {
        long changed = ++revision;
        writes = writes.handle((ignored, error) -> null)
                .thenCompose(ignored -> async.supply(() -> {
                    change.run();
                    return (Void) null;
                }).future());
        async.onMain(writes, (ignored, error) -> {
            if (error != null) Log.err("Cannot persist event state", error);
            if (revision == changed) refresh();
        });
        return writes;
    }
}
