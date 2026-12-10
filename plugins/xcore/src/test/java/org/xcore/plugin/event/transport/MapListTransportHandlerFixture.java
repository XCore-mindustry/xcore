package org.xcore.plugin.event.transport;

import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.InlineStorageExecutor;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.MapDataRepository;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.service.map.MapCatalogService;
import org.xcore.plugin.service.map.MapEntities;

import static org.mockito.Mockito.mock;

/**
 * Builds a {@link MapListTransportHandler} with mocks for every dependency. A test replaces only the
 * fields it cares about, so a new dependency is added here once instead of in every test.
 */
public final class MapListTransportHandlerFixture {
    public NetworkService network = mock(NetworkService.class);
    public TomlXcoreConfig config = new TomlXcoreConfig();
    public MapCatalogService catalog = mock(MapCatalogService.class);
    public MapDataRepository maps = mock(MapDataRepository.class);
    public Async async = new Async(InlineStorageExecutor.create(), Runnable::run);
    /** Knows no map totals, so lists show each file's own record. */
    public MapEntities entities = mock(MapEntities.class);

    public MapListTransportHandler build() {
        return new MapListTransportHandler(network, config, catalog, maps, async, entities);
    }
}
