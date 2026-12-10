package org.xcore.plugin.session;

import mindustry.gen.Player;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.permission.PermissionService;
import org.xcore.plugin.service.TopMenuCacheService;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Builds a {@link SessionService} with mocks for every dependency. A test replaces only the
 * fields it cares about, so a new dependency is added here once instead of in every test.
 */
public final class SessionServiceFixture {
    public SessionFactory factory = mock(SessionFactory.class);
    public PlayerDataRepository players = mock(PlayerDataRepository.class);
    public TopMenuCacheService topMenuCache = mock(TopMenuCacheService.class);
    public PermissionService permissions = mock(PermissionService.class);
    private SessionService built;

    public SessionService build() {
        return built = new SessionService(factory, players, topMenuCache, permissions);
    }

    /** A service over {@code players}, with mocks for the rest. */
    public static SessionService with(PlayerDataRepository players) {
        var fixture = new SessionServiceFixture();
        fixture.players = players;
        return fixture.build();
    }

    /** Logs {@code session} in on the last built service the way a join does, keyed by its data's uuid. */
    public void login(Session session) {
        Player player = mock(Player.class);
        when(player.uuid()).thenReturn(session.data.uuid);
        when(factory.create(player, session.data)).thenReturn(session);
        built.registerLogin(player, session.data);
    }
}
