package org.xcore.plugin.ui.menu.main;

import org.xcore.plugin.cloud.CloudService;
import org.xcore.plugin.common.BuildInfo;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.InlineStorageExecutor;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.PrivateMessageRepository;
import org.xcore.plugin.gamemode.pvp.guide.MiniPvPGuideService;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.social.friends.FriendService;
import org.xcore.plugin.ui.MenuService;
import org.xcore.plugin.ui.menu.DiscordMenu;
import org.xcore.plugin.ui.menu.EventMenu;
import org.xcore.plugin.ui.menu.HelpMenu;
import org.xcore.plugin.ui.menu.MapMenu;
import org.xcore.plugin.ui.menu.PlayerMenu;
import org.xcore.plugin.ui.menu.SeasonMenu;
import org.xcore.plugin.ui.menu.ServerMenu;
import org.xcore.plugin.ui.menu.TopMenu;
import org.xcore.plugin.ui.menu.friends.FriendsMenu;
import org.xcore.plugin.ui.menu.messages.MessageMenu;

import java.util.concurrent.CompletableFuture;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** A main menu over mocks, with nothing new for the player until a test says otherwise. */
public class MainMenuFixture {

    public final TomlXcoreConfig config = new TomlXcoreConfig();
    public final TomlSecretsConfig secrets = new TomlSecretsConfig();
    public final CloudService cloud = mock(CloudService.class);
    public SessionService sessions = mock(SessionService.class);
    public MenuService menus = mock(MenuService.class);
    public final PrivateMessageRepository messageStore = mock(PrivateMessageRepository.class);
    public final FriendService friendService = mock(FriendService.class);
    public final ServerMenu servers = mock(ServerMenu.class);
    public final MapMenu maps = mock(MapMenu.class);
    public final EventMenu events = mock(EventMenu.class);
    public final MiniPvPGuideService guide = mock(MiniPvPGuideService.class);
    public final TopMenu top = mock(TopMenu.class);
    public final SeasonMenu seasons = mock(SeasonMenu.class);
    public final PlayerMenu players = mock(PlayerMenu.class);
    public final FriendsMenu friends = mock(FriendsMenu.class);
    public final MessageMenu messages = mock(MessageMenu.class);
    public final HelpMenu help = mock(HelpMenu.class);
    public final DiscordMenu discord = mock(DiscordMenu.class);

    public MainMenuFixture() {
        config.server.name = "hub";
        news(0, 0);
    }

    public void news(long unread, int requests) {
        when(messageStore.countUnreadAsync(any())).thenReturn(CompletableFuture.completedFuture(unread));
        when(friendService.pendingFor(any())).thenReturn(CompletableFuture.completedFuture(requests));
    }

    public MainMenu build() {
        var build = new BuildInfo();
        build.setVersion("5.18.0");
        return new MainMenu(config, secrets, build, cloud, sessions, menus,
                new Async(InlineStorageExecutor.create(), Runnable::run), messageStore, friendService, servers, maps,
                events, guide, top, seasons, players, friends, messages, help, discord);
    }
}
