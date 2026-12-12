package org.xcore.plugin.ui.menu;

import jakarta.inject.Provider;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.MapDataRepository;
import org.xcore.plugin.service.MapService;
import org.xcore.plugin.service.map.MapContentHashService;
import org.xcore.plugin.service.map.MapPreviewService;
import org.xcore.plugin.service.map.MapSummaryCache;
import org.xcore.plugin.service.map.MapVoteObserverService;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.ui.MenuService;
import org.xcore.plugin.ui.menu.map.MapUiView;

import java.time.Clock;
import java.util.concurrent.CompletableFuture;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Builds a {@link MapMenu} with mocks for every dependency. A test replaces only the
 * fields it cares about, so a new dependency is added here once instead of in every test.
 */
public final class MapMenuFixture {
    public TomlXcoreConfig config = new TomlXcoreConfig();
    public TomlSecretsConfig secrets = new TomlSecretsConfig();
    public SessionService sessions = mock(SessionService.class);
    public MapDataRepository maps = mock(MapDataRepository.class);
    public MapService mapService = mock(MapService.class);
    public org.xcore.plugin.vote.SkipVoteService skipVotes = mock(org.xcore.plugin.vote.SkipVoteService.class);
    public org.xcore.plugin.service.map.MapReputationService reputation = mock(org.xcore.plugin.service.map.MapReputationService.class);
    public org.xcore.plugin.service.map.MapCatalogService catalog = mock(org.xcore.plugin.service.map.MapCatalogService.class);
    @SuppressWarnings("unchecked")
    public Provider<EventMenu> eventMenu = mock(Provider.class);
    public MenuService menuService = mock(MenuService.class);
    public MapPreviewService previews = mock(MapPreviewService.class);
    public MapVoteObserverService observers = mock(MapVoteObserverService.class);
    /** Hashing never finishes, so nothing is written back. */
    public MapContentHashService hashing = mock(MapContentHashService.class);
    /** Reads {@link #maps} as it is when the menu is built. */
    public MapSummaryCache summaryCache;

    public MapMenuFixture() {
        when(hashing.hashAsync(any())).thenReturn(new CompletableFuture<>());
    }

    public MapMenu build() {
        var cache = summaryCache != null ? summaryCache : new MapSummaryCache(maps, Clock.systemUTC());
        return new MapMenu(config, secrets, sessions, maps, mapService, skipVotes, reputation, catalog, eventMenu,
                menuService,
                previews, observers, hashing, cache, new MapUiView(catalog));
    }
}
