package org.xcore.plugin.command.controller.client;

import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.StorageExecutor;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.localization.TranslatorLanguagesProvider;
import org.xcore.plugin.service.FindService;
import org.xcore.plugin.service.LeaderboardService;
import org.xcore.plugin.service.PlayerProfileSettingsService;
import org.xcore.plugin.service.network.RedisObserverStateStore;
import org.xcore.plugin.session.ObserverService;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.session.SessionServiceFixture;
import org.xcore.plugin.ui.menu.PlayerMenu;
import org.xcore.plugin.ui.menu.TopMenu;

import static org.mockito.Mockito.mock;

/**
 * Builds a {@link PlayerController} over a real {@link SessionService} and {@link ObserverService}
 * and mocks for the rest. Async results run on the calling thread.
 */
public final class PlayerControllerFixture {
    public SessionServiceFixture sessionFixture = new SessionServiceFixture();
    public PlayerDataRepository repository = sessionFixture.players;
    public RedisObserverStateStore observerStore = mock(RedisObserverStateStore.class);
    public PlayerMenu menu = mock(PlayerMenu.class);
    public TopMenu topMenu = mock(TopMenu.class);
    public Async async = new Async(mock(StorageExecutor.class), Runnable::run);
    public LeaderboardService leaderboard = mock(LeaderboardService.class);
    public PlayerProfileSettingsService profileSettings = mock(PlayerProfileSettingsService.class);
    public SessionService sessions = sessionFixture.build();
    public FindService find = new FindService(sessions, repository, mock(TranslatorLanguagesProvider.class));

    public PlayerController build() {
        return new PlayerController(sessions, find, new ObserverService(sessions, observerStore, async),
                menu, topMenu, async, leaderboard, profileSettings);
    }
}
