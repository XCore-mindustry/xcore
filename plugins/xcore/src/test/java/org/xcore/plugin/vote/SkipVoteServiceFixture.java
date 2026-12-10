package org.xcore.plugin.vote;

import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.event.RoundScope;
import org.xcore.plugin.service.GameStateService;
import org.xcore.plugin.service.MapService;
import org.xcore.plugin.session.SessionService;

import static org.mockito.Mockito.mock;

/**
 * Builds a {@link SkipVoteService} with mocks for every dependency. A test replaces only the
 * fields it cares about, so a new dependency is added here once instead of in every test.
 */
public final class SkipVoteServiceFixture {
    public SessionService sessions = mock(SessionService.class);
    public TomlXcoreConfig config = new TomlXcoreConfig();
    public TomlSecretsConfig secrets = new TomlSecretsConfig();
    public VoteService votes = mock(VoteService.class);
    public VoteNewWaveFactory newWaveVotes = mock(VoteNewWaveFactory.class);
    public VoteRtvFactory rtvVotes = mock(VoteRtvFactory.class);
    public GameStateService gameState = mock(GameStateService.class);
    public RoundScope roundScope = new RoundScope();
    public MapService maps = mock(MapService.class);

    public SkipVoteService build() {
        return new SkipVoteService(sessions, config, secrets, votes, newWaveVotes, rtvVotes, gameState, roundScope, maps);
    }
}
