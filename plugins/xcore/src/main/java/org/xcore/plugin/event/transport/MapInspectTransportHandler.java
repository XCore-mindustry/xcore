package org.xcore.plugin.event.transport;

import arc.util.Log;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.service.map.MapInspectionService;
import org.xcore.plugin.service.network.MapsProtocolMapper;
import org.xcore.protocol.generated.messages.maps.MapsMessages.MapsInspectRequestV1;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** Answers maps.inspect: reads a map file the bot points at, without installing it. */
@Singleton
@RequiredArgsConstructor
public class MapInspectTransportHandler {
    private static final int MAX_INSPECTIONS = 4;

    private final NetworkService network;
    private final TomlXcoreConfig config;
    private final Async async;
    private final MapInspectionService inspection;
    private final AtomicInteger inspectionsInFlight = new AtomicInteger();

    public void registerListeners() {
        network.subscribe(MapsInspectRequestV1.class, this::inspect);
    }

    /** Redis callbacks are workers; registry capture is the only game-thread step. */
    void inspect(MapsInspectRequestV1 request) {
        if (!config.server.name.equals(request.server())) return;
        if (inspectionsInFlight.incrementAndGet() > MAX_INSPECTIONS) {
            inspectionsInFlight.decrementAndGet();
            network.respondError(request, "REJECTED", "Map inspection is busy");
            return;
        }
        var started = new AtomicBoolean();
        async.supply(() -> {
            started.set(true);
            try {
                var captured = new CompletableFuture<MapInspectionService.Context>();
                async.main(() -> {
                    if (captured.isDone()) return;
                    try { captured.complete(inspection.capture()); }
                    catch (RuntimeException error) { captured.completeExceptionally(error); }
                });
                MapInspectionService.Context context;
                try { context = captured.get(5, TimeUnit.SECONDS); }
                catch (Exception error) {
                    captured.cancel(false);
                    if (error instanceof InterruptedException) Thread.currentThread().interrupt();
                    network.respondError(request, "FAILED", "Map inspection registry could not be captured");
                    return null;
                }
                var result = inspection.inspect(request.file(), request.profile(), context);
                network.respond(request, MapsProtocolMapper.toInspectResponse(request.server(), result));
            } catch (RuntimeException error) {
                Log.warn("Map inspection failed: @", error.toString());
                try { network.respondError(request, "FAILED", "Map inspection failed"); }
                catch (RuntimeException publishError) { Log.warn("Could not publish map inspection error: @", publishError.toString()); }
            } finally { inspectionsInFlight.decrementAndGet(); }
            return null;
        }).future().whenComplete((ignored, error) -> {
            // A rejected task never entered the worker. This continuation stays on its Redis caller.
            if (error != null && !started.get()) {
                inspectionsInFlight.decrementAndGet();
                network.respondError(request, "REJECTED", "Map inspection storage is busy");
            }
        });
    }
}
