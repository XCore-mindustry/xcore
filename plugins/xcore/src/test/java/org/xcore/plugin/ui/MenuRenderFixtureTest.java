package org.xcore.plugin.ui;

import arc.Application;
import arc.Core;
import arc.mock.MockApplication;
import com.ospx.flubundle.Bundle;
import mindustry.core.GameState;
import mindustry.gen.MenuBuilderCallPacket;
import mindustry.gen.Player;
import mindustry.net.NetConnection;
import mindustry.ui.builder.MenuResult;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.FieldSource;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.InlineStorageExecutor;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.integration.profile.ProfileSection;
import org.xcore.plugin.integration.profile.ProfileSectionView;
import org.xcore.plugin.integration.top.LeaderboardEntry;
import org.xcore.plugin.integration.top.LeaderboardPage;
import org.xcore.plugin.integration.top.LeaderboardPageRequest;
import org.xcore.plugin.integration.top.TopCategoryProvider;
import org.xcore.plugin.integration.top.TopCategoryRegistry;
import org.xcore.plugin.integration.top.TopScope;
import org.xcore.plugin.model.AggregatedPlayerStats;
import org.xcore.plugin.model.ModeStatsSummary;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.PlayerStatsOverview;
import org.xcore.plugin.model.PrivateMessage;
import org.xcore.plugin.permission.RolesWorld;
import org.xcore.plugin.service.PrivateMessageService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionFixture;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.ui.kit.LayoutAssert;
import org.xcore.plugin.ui.menu.PlayerMenu;
import org.xcore.plugin.ui.menu.PlayerProfileUiController;
import org.xcore.plugin.ui.menu.PlayerSettingsUiController;
import org.xcore.plugin.ui.menu.ProfileDetails;
import org.xcore.plugin.ui.menu.TopMenu;
import org.xcore.plugin.ui.menu.TopUiController;
import org.xcore.plugin.ui.menu.TopView;
import org.xcore.plugin.ui.menu.main.MainMenuFixture;
import org.xcore.plugin.ui.menu.messages.MessageMenu;
import org.xcore.testkit.ui.MenuFixtures;
import org.xcore.plugin.ui.menu.PlayerMenuFixture;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static java.util.concurrent.CompletableFuture.completedFuture;
import static mindustry.Vars.state;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Opt-in fixtures for the real-client renderer of mindustry-testkit ({@code tools/ui-render/render}):
 * the production gateway boundary supplies both the tree and its envelope.
 */
@Tag("ui-render")
class MenuRenderFixtureTest {
    private final Path output = Path.of(System.getProperty("xcore.uiRenderOutput", "build/ui-render/packets"));
    private Application previousApp;
    private GameState previousState;
    private MenuService menus;
    private Session session;
    private SessionService sessions;
    private String fixture;

    @BeforeEach
    void setUp() {
        previousApp = Core.app;
        previousState = state;
        Core.app = new MockApplication();
        state = new GameState();
        sessions = mock(SessionService.class);
        MindustryMenuGateway gateway = mock(MindustryMenuGateway.class);
        doAnswer(call -> {
            MenuBuilderCallPacket packet = new MenuBuilderCallPacket();
            packet.id = call.getArgument(1);
            packet.token = call.getArgument(2);
            packet.title = call.getArgument(3);
            packet.hideOnClick = call.getArgument(4);
            packet.hidePrevious = call.getArgument(5);
            packet.fillScreen = call.getArgument(6);
            packet.builder = call.getArgument(7);
            writePacket(fixture, packet);
            return null;
        }).when(gateway).menuBuilder(any(), anyInt(), anyLong(), nullable(String.class),
                anyBoolean(), anyBoolean(), anyBoolean(), any());
        menus = new MenuService(() -> sessions, gateway);
        menus.init();

        PlayerData data = new PlayerData("viewer-uuid", true);
        data.pid = 1;
        data.nickname = "W".repeat(40);
        data.customNickname = "[#ff8800]" + "W".repeat(40);
        data.description = "A long profile description. ".repeat(8).substring(0, 200);
        data.globalChatVisible = true;
        data.discordRelayVisible = false;
        data.leaderboard = true;
        Player player = Player.create();
        player.con = mock(NetConnection.class);
        session = SessionFixture.withBundle(Bundle.INSTANCE, player, data, menus);
        session.permissions = RolesWorld.permissionsFor(session);
        when(sessions.get(anyString())).thenReturn(session);
    }

    @AfterEach
    void tearDown() {
        Core.app = previousApp;
        state = previousState;
    }

    @ParameterizedTest
    @FieldSource("org.xcore.plugin.ui.kit.LayoutAssert#LANGUAGES")
    void exportPrivateMessages(String language) {
        session.localization = LayoutAssert.localization(language);
        var service = mock(PrivateMessageService.class);
        var config = new TomlSecretsConfig();
        var menu = new MessageMenu(config, sessions, service, menus,
                new Async(InlineStorageExecutor.create(), Runnable::run));
        var messages = new ArrayList<PrivateMessage>();
        var blocked = new ArrayList<PlayerData>();
        for (int i = 0; i < config.pagination.privateMessagesPerPage; i++) {
            messages.add(PrivateMessage.builder().id(new ObjectId()).fromName("Player" + i).fromPid(1234 + i)
                    .message("Meet me at the northern bridge before the next wave.").createdModelTime(1700000000000L)
                    .readAt(i % 2).build());
            blocked.add(PlayerData.builder().nickname("Player" + i).pid(1234 + i).build());
        }
        String uuid = session.data.uuid;
        when(service.inbox(uuid, 1)).thenReturn(completedFuture(new PrivateMessageService.InboxPage(1, 3, 5, messages)));
        when(service.getMessage(messages.get(1).id, uuid)).thenReturn(completedFuture(messages.get(1)));
        when(service.listBlocked(session)).thenReturn(completedFuture(blocked));
        when(sessions.streamCached()).thenAnswer(ignored -> blocked.stream().limit(4)
                .map(player -> SessionFixture.create(session.player, player, menus)));
        fixture = "messages-" + language + "-inbox";
        menu.inbox(session);
        assertThat(output.resolve(fixture + ".packet")).isNotEmptyFile();
        press("messages-" + language + "-details", "action:read:" + messages.get(1).id.toHexString());
        press("messages-" + language + "-compose", "action:compose");
        press("messages-" + language + "-blocked", "action:blocked");
    }

    @ParameterizedTest
    @FieldSource("org.xcore.plugin.ui.kit.LayoutAssert#LANGUAGES")
    void exportMainMenu(String language) {
        session.localization = LayoutAssert.localization(language);
        var main = new MainMenuFixture();
        main.config.server.displayName = "Mini-PvP";
        main.sessions = sessions;
        main.menus = menus;
        when(sessions.getCachedCount()).thenReturn(14);
        when(main.guide.hostsMode()).thenReturn(true);
        // The counts reach an open menu as a patch, which is no packet of its own: opened with them in place.
        main.news(3, 1);
        fixture = "main-" + language + "-menu";
        main.build().open(session);
        assertThat(output.resolve(fixture + ".packet")).isNotEmptyFile();
        session.activeUiSession().open();
        press("main-" + language + "-about", "action:open:ABOUT");

        // Any menu reached from the main one has the way back above it.
        var playerMenu = new PlayerMenuFixture();
        playerMenu.sessions = sessions;
        playerMenu.menus = menus;
        fixture = "main-" + language + "-reached";
        menus.openFrom(session, () -> { }, () -> playerMenu.build().openSettingsUi(session, session.data));
        assertThat(output.resolve(fixture + ".packet")).isNotEmptyFile();
    }

    private void press(String name, String action) {
        fixture = name;
        var result = new MenuResult();
        result.token = session.activeUiSession().token();
        result.result = action;
        menus.onMenuBuilderResult(session, result);
        assertThat(output.resolve(name + ".packet")).isNotEmptyFile();
    }

    @ParameterizedTest
    @FieldSource("org.xcore.plugin.ui.kit.LayoutAssert#LANGUAGES")
    void exportLocalizedMenus(String language) throws IOException {
        session.localization = LayoutAssert.localization(language);
        var playerMenu = new PlayerMenuFixture();
        playerMenu.sessions = sessions;
        playerMenu.menus = menus;
        PlayerMenu players = playerMenu.build();
        for (var tab : PlayerSettingsUiController.Tab.values()) {
            fixture = "settings-" + language + "-" + tab.name().toLowerCase(Locale.ROOT);
            players.openSettingsUi(session, session.data, tab);
            assertThat(output.resolve(fixture + ".packet")).isNotEmptyFile();
        }

        // The profile of a player with every mode played: the overview's recent matches and the statistics tab.
        long now = System.currentTimeMillis();
        long hour = 3_600_000L;
        List<PlayerStatsOverview.RecentMatch> recent = List.of(
                new PlayerStatsOverview.RecentMatch("PVP", "WIN", now - hour, "Frozen Forest"),
                new PlayerStatsOverview.RecentMatch("PVP", "LOSS", now - 2 * hour, "Craters"),
                new PlayerStatsOverview.RecentMatch("HEXED", "LEFT", now - 26 * hour, "Hexed Classic"),
                new PlayerStatsOverview.RecentMatch("SURVIVAL", "WIN", now - 60 * hour, null),
                new PlayerStatsOverview.RecentMatch("EVENT", "NOT_COUNTED", now - 400 * 24 * hour,
                        "Fortress v12"));
        var stats = new PlayerStatsOverview(
                new AggregatedPlayerStats(477, 189, 1_234_567, 345_678, 0, 0, 0),
                new ModeStatsSummary(302, 160, 0, 0, 0, 0, 113, 3, 17, 210 * hour, false),
                new ModeStatsSummary(51, 10, 87, 34, 0, 0, 29, 0, 4, 31 * hour, true),
                new ModeStatsSummary(98, 12, 0, 0, 1, 31, 40, 0, 3, 64 * hour, false),
                "ready", false, true, 184, 3, recent, 312 * hour);
        ProfileSectionView ladder = local -> new ProfileSection(
                "[accent]\uf7a9[] [white]Mini-PvP:[] [#b4c7dc]Diamond I[] [accent]1642[]",
                List.of("[white]112[]", "[lime]61%[]", "[accent]#4[]"),
                List.of("[lightgray]Season 3: 12d 4h[]", "[lightgray]58 ELO -> Master[]"));
        // An ordinary player, so the shots read like a real profile; the settings fixtures cover the long names.
        PlayerData target = new PlayerData("gudinni-uuid", true);
        target.pid = 421079;
        target.nickname = "gudinni";
        target.customNickname = "[#7fc8ff]gudinni";
        target.description = "PvP и Hexed с 2022. Ищу тиммейтов на вечер";
        target.createdModelTime = now - 900L * 24 * hour;
        target.totalPlayTime = 41_250;
        for (var tab : List.of(PlayerProfileUiController.Tab.OVERVIEW, PlayerProfileUiController.Tab.STATS)) {
            fixture = "profile-" + language + "-" + tab.name().toLowerCase(Locale.ROOT);
            players.openProfileUi(session, target, tab, new ProfileDetails(stats, 3, List.of(ladder)));
            assertThat(output.resolve(fixture + ".packet")).isNotEmptyFile();
        }

        List<LeaderboardEntry> entries = new ArrayList<>();
        for (int i = 0; i < TopUiController.PLAYERS_PER_PAGE; i++) {
            entries.add(new LeaderboardEntry(i == 3 ? "viewer-uuid" : "uuid-" + i, 1238 + i,
                    "Player" + i, "2147483", Map.of("customNickname", "[#ff8800]" + "W".repeat(40),
                    "activeBadge", "developer", "admin", "true", "leagueName", "DIAMOND",
                    "rankName", "veteran"), ""));
        }
        TopCategoryRegistry registry = new TopCategoryRegistry();
        for (String category : List.of("MINI_PVP", "HEXED", "PLAYTIME", "HEXED_LEGACY")) {
            registry.register(new TopCategoryProvider() {
                public String id() { return category; }
                public String displayName(org.xcore.plugin.localization.Localization local) {
                    return switch (category) {
                        case "MINI_PVP" -> local.t("top-menu-category-mini-pvp");
                        case "PLAYTIME" -> local.t("top-menu-category-playtime");
                        case "HEXED" -> local.t("top-menu-category-hexed");
                        default -> "Legacy Hexed";
                    };
                }
                public List<TopScope> scopes() {
                    return List.of(new TopScope("3", true, Map.of()), new TopScope("2", false, Map.of()));
                }
                public LeaderboardPage loadPage(LeaderboardPageRequest request) {
                    return new LeaderboardPage(124, entries, true, "next", 123_456L, 1241);
                }
            });
        }
        var controller = new TopUiController(mock(TopMenu.class), registry, players, sessions,
                new Async(InlineStorageExecutor.create(), Runnable::run), new TopView(), session);
        fixture = "top-" + language + "-crowded";
        var query = controller.query("MINI_PVP", null, 124, "cursor", new ArrayDeque<>(List.of("previous")));
        menus.openUi(session, controller, controller.model(controller.fetch(query, session.data)), true);
        assertThat(output.resolve(fixture + ".packet")).isNotEmptyFile();
    }

    private void writePacket(String name, MenuBuilderCallPacket packet) throws IOException {
        MenuFixtures.write(output, name, packet);
    }
}
