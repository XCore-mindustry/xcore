package org.xcore.plugin.service;

import org.xcore.plugin.concurrent.MainThreadDispatcher;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.EventDataRepository;
import org.xcore.plugin.database.repository.MapDataRepository;
import org.xcore.plugin.database.repository.MapUploadRepository;
import org.xcore.plugin.event.RoundScope;
import org.xcore.plugin.service.map.MapContentHashService;
import org.xcore.plugin.service.map.MapIdentityCatalog;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.vote.VoteNewWaveFactory;
import org.xcore.plugin.vote.VoteRtvFactory;
import org.xcore.plugin.vote.VoteService;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Builds a {@link MapService} with mocks for every dependency. A test replaces only the
 * fields it cares about, so a new dependency is added here once instead of in every test.
 */
public final class MapServiceFixture {
    public EventDataRepository events = mock(EventDataRepository.class);
    public MapDataRepository maps = mock(MapDataRepository.class);
    public SessionService sessions = mock(SessionService.class);
    public TomlXcoreConfig config = new TomlXcoreConfig();
    public TomlSecretsConfig secrets = new TomlSecretsConfig();
    public VoteService votes = mock(VoteService.class);
    public VoteNewWaveFactory newWaveVotes = mock(VoteNewWaveFactory.class);
    public VoteRtvFactory rtvVotes = mock(VoteRtvFactory.class);
    public GameStateService gameState = mock(GameStateService.class);
    public RoundScope roundScope = new RoundScope();
    /** A real, empty catalog: nothing is hashed until a test rebuilds it. */
    public MapIdentityCatalog catalog = new MapIdentityCatalog(mock(MapContentHashService.class),
            MainThreadDispatcher.mindustry());
    public MapUploadRepository uploads = mock(MapUploadRepository.class);

    public MapServiceFixture() {
        when(uploads.snapshotAsync(anyList())).thenReturn(CompletableFuture.completedFuture(Map.of()));
    }

    public MapService build() {
        return new MapService(events, maps, sessions, config, secrets, votes, newWaveVotes, rtvVotes,
                gameState, roundScope, catalog, uploads);
    }
}
