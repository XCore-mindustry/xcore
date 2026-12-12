package org.xcore.plugin.ui.menu;

import com.ospx.flubundle.Bundle;
import jakarta.inject.Provider;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.database.repository.GameDataRepository;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.integration.profile.ProfileSectionRegistry;
import org.xcore.plugin.permission.TargetHierarchy;
import org.xcore.plugin.service.PlayerDisplayService;
import org.xcore.plugin.service.PlayerProfileSettingsService;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.ui.MenuService;

import static org.mockito.Mockito.mock;

/**
 * Builds a {@link PlayerMenu} with mocks for every dependency. A test replaces only the
 * fields it cares about. The default {@link Async} is a mock, so profile details never load
 * unless a test stubs it.
 */
public final class PlayerMenuFixture {
    public TomlSecretsConfig secrets = new TomlSecretsConfig();
    public SessionService sessions = mock(SessionService.class);
    public GameDataRepository games = mock(GameDataRepository.class);
    public PlayerDataRepository players = mock(PlayerDataRepository.class);
    public Bundle bundle = Bundle.INSTANCE;
    public PlayerDisplayService display = mock(PlayerDisplayService.class);
    public PlayerProfileSettingsService profileSettings = mock(PlayerProfileSettingsService.class);
    public AuditHistoryMenu auditHistory = mock(AuditHistoryMenu.class);
    public MenuService menus = mock(MenuService.class);
    public Async async = mock(Async.class);
    public ProfileSectionRegistry sections = new ProfileSectionRegistry();
    public TargetHierarchy hierarchy = TargetHierarchy.none();
    /** No match history unless a test gives one. */
    public Provider<MatchHistoryMenu> matchHistory = () -> null;
    public PlayerProfileView profileView = PlayerProfileUiControllerFixture.view();

    public PlayerMenu build() {
        return new PlayerMenu(secrets, sessions, games, players, bundle, display, profileSettings, auditHistory,
                menus, async, sections, hierarchy, matchHistory, profileView);
    }
}
