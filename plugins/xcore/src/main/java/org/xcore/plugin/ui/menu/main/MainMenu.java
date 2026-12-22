package org.xcore.plugin.ui.menu.main;

import arc.util.Log;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.gen.Iconc;
import org.xcore.plugin.cloud.CloudService;
import org.xcore.plugin.common.BuildInfo;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.PrivateMessageRepository;
import org.xcore.plugin.gamemode.pvp.guide.MiniPvPGuideService;
import org.xcore.plugin.session.Session;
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
import org.xcore.plugin.ui.menu.main.MainModel.Link;
import org.xcore.plugin.ui.menu.main.MainModel.Page;
import org.xcore.plugin.ui.menu.main.MainUiController.MainEvent;
import org.xcore.plugin.ui.menu.messages.MessageMenu;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

/**
 * Entry point of the main menu ({@code /main}), which leads to every other menu of the server.
 * A menu opened from here has a way back to it on top, see {@link MenuService#openFrom}.
 */
@Singleton
@RequiredArgsConstructor
public class MainMenu {

    private final TomlXcoreConfig config;
    private final TomlSecretsConfig secretsConfig;
    private final BuildInfo buildInfo;
    private final CloudService cloud;
    private final SessionService sessions;
    private final MenuService menuService;
    private final Async async;
    private final PrivateMessageRepository privateMessages;
    private final FriendService friendService;

    private final ServerMenu servers;
    private final MapMenu maps;
    private final EventMenu events;
    private final MiniPvPGuideService pvpGuide;
    private final TopMenu top;
    private final SeasonMenu seasons;
    private final PlayerMenu players;
    private final FriendsMenu friends;
    private final MessageMenu messages;
    private final HelpMenu help;
    private final DiscordMenu discord;

    public void open(Session session) {
        open(session, Page.MENU);
    }

    /** The page about the server, where {@code /information} leads. */
    public void about(Session session) {
        open(session, Page.ABOUT);
    }

    private void open(Session session, Page page) {
        if (session == null || session.player == null || session.data == null) return;
        session.clear();
        session.setHome(null);

        var dialog = menuService.openUi(session, new MainUiController(this, session, new MainView(session)),
                model(page), true);
        if (dialog == null) return;
        var unread = privateMessages.countUnreadAsync(session.data.uuid);
        dialog.<MainEvent>run("news", news -> async.onMain(
                unread.thenCombine(friendService.pendingFor(session.data),
                        (count, requests) -> new MainEvent.News(count.intValue(), requests)),
                (counted, error) -> {
                    if (error != null) {
                        // The menu is whole without the counts.
                        Log.err("Failed to count what is new for " + session.data.uuid, error);
                        return;
                    }
                    news.dispatch(counted);
                }));
    }

    private MainModel model(Page page) {
        var links = secretsConfig.externalLinks;
        String name = config.server.displayName.isEmpty() ? config.server.name : config.server.displayName;
        return new MainModel(page, name, sessions.getCachedCount(),
                Arrays.stream(Destination.values()).filter(this::offered).toList(), 0, 0, buildInfo.getVersion(),
                Stream.of(new Link(Iconc.home, "site", links.siteUrl, true),
                        new Link(Iconc.discord, "discord", links.discordUrl, true),
                        new Link(Iconc.discord, "discord-red-vs-blue", links.discordRedVSBlueUrl, true),
                        new Link(Iconc.github, "github", links.githubUrl, false),
                        new Link(Iconc.bookOpen, "weblate", links.weblateUrl, false),
                        new Link(Iconc.star, "donatello", links.donatelloUrl, false))
                        .filter(link -> link.url() != null && !link.url().isBlank()).toList());
    }

    private boolean offered(Destination destination) {
        return !cloud.isCommandDisabled(destination.command) && switch (destination) {
            case EVENTS -> "event".equals(config.server.name);
            case PVP_GUIDE -> pvpGuide.hostsMode();
            default -> true;
        };
    }

    void go(Session session, Destination destination) {
        String uuid = session.data.uuid;
        menuService.openFrom(session, () -> open(session), switch (destination) {
            case SERVERS -> () -> servers.open(session);
            case MAPS -> () -> maps.maps(uuid, 1);
            case PLAYERS -> () -> players.players(uuid, 1);
            case EVENTS -> () -> events.main(uuid);
            case PVP_GUIDE -> () -> pvpGuide.open(session);
            case TOP -> () -> top.top(uuid);
            case SEASON -> () -> seasons.open(session);
            case PROFILE -> () -> players.openProfileUi(session, session.data);
            case FRIENDS -> () -> friends.open(session);
            case MESSAGES -> () -> messages.inbox(session);
            case SETTINGS -> () -> players.openSettingsUi(session, session.data);
            case COMMANDS -> () -> help.open(session);
            case DISCORD -> () -> discord.main(uuid);
            case ABOUT -> () -> about(session);
        });
    }

    void openLink(Session session, Link link) {
        menuService.openUri(session, link.url());
    }
}
