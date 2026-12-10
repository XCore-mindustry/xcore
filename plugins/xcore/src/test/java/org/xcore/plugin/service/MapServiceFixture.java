package org.xcore.plugin.service;

import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.EventDataRepository;
import org.xcore.plugin.database.repository.MapDataRepository;

import static org.mockito.Mockito.mock;

/**
 * Builds a {@link MapService} with mocks for every dependency. A test replaces only the
 * fields it cares about, so a new dependency is added here once instead of in every test.
 */
public final class MapServiceFixture {
    public EventDataRepository events = mock(EventDataRepository.class);
    public MapDataRepository maps = mock(MapDataRepository.class);
    public TomlXcoreConfig config = new TomlXcoreConfig();

    public MapService build() {
        return new MapService(events, maps, config);
    }
}
