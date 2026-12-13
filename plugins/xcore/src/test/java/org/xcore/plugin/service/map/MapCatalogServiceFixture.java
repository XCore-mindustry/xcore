package org.xcore.plugin.service.map;

import org.xcore.plugin.concurrent.MainThreadDispatcher;
import org.xcore.plugin.database.repository.MapDataRepository;
import org.xcore.plugin.database.repository.MapUploadRepository;
import org.xcore.plugin.service.MapServiceFixture;
import org.xcore.plugin.session.SessionService;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Builds a {@link MapCatalogService} with mocks for every dependency. A test replaces only the
 * fields it cares about, so a new dependency is added here once instead of in every test.
 */
public final class MapCatalogServiceFixture {
    /** A real lookup, so the catalog reads the maps a test puts in {@code Vars.maps}. */
    public MapServiceFixture mapService = new MapServiceFixture();
    public MapDataRepository maps = mock(MapDataRepository.class);
    public SessionService sessions = mock(SessionService.class);
    /** A real, empty catalog: nothing is hashed until a test rebuilds it. */
    public MapIdentityCatalog catalog = new MapIdentityCatalog(mock(MapContentHashService.class),
            MainThreadDispatcher.mindustry());
    public MapUploadRepository uploads = mock(MapUploadRepository.class);

    public MapCatalogServiceFixture() {
        when(uploads.snapshotAsync(anyList())).thenReturn(CompletableFuture.completedFuture(Map.of()));
    }

    public MapCatalogService build() {
        return new MapCatalogService(mapService.build(), maps, sessions, catalog, uploads);
    }
}
