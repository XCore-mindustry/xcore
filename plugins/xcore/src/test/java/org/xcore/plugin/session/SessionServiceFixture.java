package org.xcore.plugin.session;

import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.permission.PermissionService;
import org.xcore.plugin.service.TopMenuCacheService;

import static org.mockito.Mockito.mock;

/**
 * Builds a {@link SessionService} with mocks for every dependency. A test replaces only the
 * fields it cares about, so a new dependency is added here once instead of in every test.
 */
public final class SessionServiceFixture {
    public SessionFactory factory = mock(SessionFactory.class);
    public PlayerDataRepository players = mock(PlayerDataRepository.class);
    public TopMenuCacheService topMenuCache = mock(TopMenuCacheService.class);
    public PermissionService permissions = mock(PermissionService.class);

    public SessionService build() {
        return new SessionService(factory, players, topMenuCache, permissions);
    }

    /** A service over {@code players}, with mocks for the rest. */
    public static SessionService with(PlayerDataRepository players) {
        var fixture = new SessionServiceFixture();
        fixture.players = players;
        return fixture.build();
    }
}
