package org.xcore.plugin.event.transport;

import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.InlineStorageExecutor;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.service.map.MapInspectionService;

import static org.mockito.Mockito.mock;

/**
 * Builds a {@link MapInspectTransportHandler} with mocks for every dependency. A test replaces only the
 * fields it cares about, so a new dependency is added here once instead of in every test.
 */
public final class MapInspectTransportHandlerFixture {
    public NetworkService network = mock(NetworkService.class);
    public TomlXcoreConfig config = new TomlXcoreConfig();
    public Async async = new Async(InlineStorageExecutor.create(), Runnable::run);
    public MapInspectionService inspection = mock(MapInspectionService.class);

    public MapInspectTransportHandler build() {
        return new MapInspectTransportHandler(network, config, async, inspection);
    }
}
