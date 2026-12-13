package org.xcore.plugin.event.transport;

import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.InlineStorageExecutor;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.MapDataRepository;
import org.xcore.plugin.database.repository.MapUploadRepository;
import org.xcore.plugin.service.MapService;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.service.map.MapCatalogService;
import org.xcore.plugin.service.map.MapEntities;
import org.xcore.plugin.service.map.MapTrash;

import java.time.Clock;
import java.util.concurrent.CompletableFuture;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Builds a {@link MapTransportHandler} with mocks for every dependency. A test replaces only the
 * fields it cares about, so a new dependency is added here once instead of in every test.
 */
public final class MapTransportHandlerFixture {
    public NetworkService network = mock(NetworkService.class);
    public TomlXcoreConfig config = new TomlXcoreConfig();
    public MapService mapService = mock(MapService.class);
    /** Rebuilds and refreshes finish at once. */
    public MapCatalogService catalog = mock(MapCatalogService.class);
    public MapDataRepository maps = mock(MapDataRepository.class);
    public Async async = new Async(InlineStorageExecutor.create(), Runnable::run);
    public MapUploadRepository uploads = mock(MapUploadRepository.class);
    /** A real trash with the default retention, under {@code Vars.customMapDirectory}. */
    public MapTrash trash = new MapTrash(new TomlSecretsConfig(), Clock.systemUTC());
    /** Knows no map totals, so lists show each file's own record. */
    public MapEntities entities = mock(MapEntities.class);

    public MapTransportHandlerFixture() {
        when(catalog.rebuildIdentityCatalogAsync()).thenReturn(CompletableFuture.completedFuture(null));
        when(catalog.refreshAttribution()).thenReturn(CompletableFuture.completedFuture(null));
    }

    public MapTransportHandler build() {
        return new MapTransportHandler(network, config, mapService, catalog, maps, async, uploads, trash, entities);
    }
}
