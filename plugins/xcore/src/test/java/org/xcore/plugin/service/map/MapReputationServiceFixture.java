package org.xcore.plugin.service.map;

import org.xcore.plugin.database.repository.MapDataRepository;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.session.SessionService;

import java.util.concurrent.CompletableFuture;

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Builds a {@link MapReputationService} with mocks for every dependency. A test replaces only the
 * fields it cares about, so a new dependency is added here once instead of in every test.
 */
public final class MapReputationServiceFixture {
    public MapDataRepository maps = mock(MapDataRepository.class);
    public SessionService sessions = mock(SessionService.class);
    public PlayerDataRepository players = mock(PlayerDataRepository.class);

    public MapReputationServiceFixture() {
        when(players.putMapVoteAsync(anyString(), anyString(), anyBoolean())).thenReturn(CompletableFuture.completedFuture(true));
        when(players.removeMapVoteAsync(anyString(), anyString())).thenReturn(CompletableFuture.completedFuture(true));
    }

    public MapReputationService build() {
        return new MapReputationService(maps, sessions, players);
    }
}
