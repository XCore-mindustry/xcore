package org.xcore.plugin.service;

import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.map.MapRecords;

import static org.mockito.Mockito.mock;

/**
 * Builds a {@link MapService} with mocks for every dependency. A test replaces only the
 * fields it cares about, so a new dependency is added here once instead of in every test.
 */
public final class MapServiceFixture {
    public EventRotation events = mock(EventRotation.class);
    public MapRecords records = mock(MapRecords.class);
    public TomlXcoreConfig config = new TomlXcoreConfig();

    public MapService build() {
        return new MapService(events, records, config);
    }
}
