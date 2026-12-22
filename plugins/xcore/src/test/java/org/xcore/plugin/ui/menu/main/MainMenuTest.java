package org.xcore.plugin.ui.menu.main;

import com.ospx.flubundle.Bundle;
import mindustry.gen.Player;
import mindustry.net.NetConnection;
import mindustry.ui.builder.MenuResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.FieldSource;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionFixture;
import org.xcore.plugin.ui.MenuService;
import org.xcore.plugin.ui.MindustryMenuGateway;
import org.xcore.plugin.ui.kit.LayoutAssert;
import org.xcore.plugin.ui.menu.main.MainModel.Page;
import org.xcore.ui.VNode;
import org.xcore.ui.kit.Screen;

import java.util.Arrays;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MainMenuTest {

    private final MainMenuFixture fixture = new MainMenuFixture();
    private final MindustryMenuGateway gateway = mock(MindustryMenuGateway.class);
    private Session session;

    @BeforeEach
    void setUp() {
        fixture.menus = new MenuService(() -> fixture.sessions, gateway);
        Player player = Player.create();
        player.con = mock(NetConnection.class);
        session = SessionFixture.withBundle(mock(Bundle.class), player, new PlayerData("viewer", true), fixture.menus);
        session.localization = LayoutAssert.localization("en");
    }

    @Test
    void aServerListsOnlyThePlacesItHas() {
        fixture.build().open(session);
        assertThat(model().destinations()).doesNotContain(Destination.EVENTS, Destination.PVP_GUIDE)
                .contains(Destination.SERVERS, Destination.TOP, Destination.FRIENDS, Destination.ABOUT);

        fixture.config.server.name = "event";
        when(fixture.guide.hostsMode()).thenReturn(true);
        when(fixture.cloud.isClientCommandDisabled("season")).thenReturn(true);
        fixture.build().open(session);
        assertThat(model().destinations()).contains(Destination.EVENTS, Destination.PVP_GUIDE)
                .doesNotContain(Destination.SEASON);

        press("action:open:SEASON");
        verify(fixture.seasons, never()).open(any());
    }

    @ParameterizedTest
    @EnumSource(value = Destination.class, names = "ABOUT", mode = EnumSource.Mode.EXCLUDE)
    void everyPlaceOpensItsMenu(Destination destination) {
        fixture.config.server.name = "event";
        when(fixture.guide.hostsMode()).thenReturn(true);
        fixture.build().open(session);

        press("action:open:" + destination.name());

        var opened = switch (destination) {
            case SERVERS -> fixture.servers;
            case MAPS -> fixture.maps;
            case EVENTS -> fixture.events;
            case PVP_GUIDE -> fixture.guide;
            case TOP -> fixture.top;
            case SEASON -> fixture.seasons;
            case PLAYERS, PROFILE, SETTINGS -> fixture.players;
            case FRIENDS -> fixture.friends;
            case MESSAGES -> fixture.messages;
            case COMMANDS -> fixture.help;
            case DISCORD -> fixture.discord;
            case ABOUT -> throw new AssertionError();
        };
        assertThat(mockingDetails(opened).getInvocations().stream()
                .filter(call -> !call.getMethod().getName().equals("hostsMode"))).hasSize(1);
        assertThat(session.home()).isNotNull();
    }

    @Test
    void whatIsNewIsPatchedIntoTheOpenMenu() {
        var unread = new CompletableFuture<Long>();
        when(fixture.messageStore.countUnreadAsync("viewer")).thenReturn(unread);
        when(fixture.friendService.pendingFor(session.data)).thenReturn(CompletableFuture.completedFuture(2));
        fixture.build().open(session);
        verify(gateway, never()).menuBuilderUpdate(any(), anyInt(), any(), any());

        unread.complete(5L);

        verify(gateway).menuBuilderUpdate(eq(session.player), anyInt(), eq("slot_main_you_wide"), any());
        verify(gateway, times(1)).menuBuilder(any(), anyInt(), org.mockito.ArgumentMatchers.anyLong(), any(),
                org.mockito.ArgumentMatchers.anyBoolean(), org.mockito.ArgumentMatchers.anyBoolean(),
                org.mockito.ArgumentMatchers.anyBoolean(), any());
        assertThat(LayoutAssert.allText(view(Screen.NARROW))).contains("5 new", "2 new");
    }

    @Test
    void countsThatFailLeaveTheMenuWhole() {
        when(fixture.messageStore.countUnreadAsync("viewer"))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("storage failed")));
        fixture.build().open(session);
        assertThat(session.hasActiveUiSession()).isTrue();
        assertThat(LayoutAssert.allText(view(Screen.NARROW))).doesNotContain(" new[]");
    }

    @Test
    void theAboutPageOpensLinksAndLeadsToTheMenu() {
        fixture.secrets.externalLinks.githubUrl = "";
        fixture.build().about(session);
        assertThat(model().page()).isEqualTo(Page.ABOUT);
        assertThat(model().links()).extracting(MainModel.Link::key).startsWith("site", "discord").doesNotContain("github");

        press("action:link:0");
        verify(gateway).openUri(session.player, fixture.secrets.externalLinks.siteUrl);
        press("action:link:99");

        press("action:menu");
        assertThat(model().page()).isEqualTo(Page.MENU);
        press("action:open:ABOUT");
        assertThat(model().page()).isEqualTo(Page.ABOUT);
    }

    @ParameterizedTest
    @FieldSource("org.xcore.plugin.ui.kit.LayoutAssert#LANGUAGES")
    void everyPageFitsEveryScreen(String language) {
        session.localization = LayoutAssert.localization(language);
        fixture.config.server.name = "event";
        fixture.config.server.displayName = "[accent]" + "W".repeat(40);
        when(fixture.guide.hostsMode()).thenReturn(true);
        fixture.news(1234, 99);
        fixture.build().open(session);
        for (Page page : Page.values()) {
            MainModel shown = model().on(page);
            for (Screen screen : Screen.ALL) {
                VNode window = new MainView(session).window(shown, screen);
                LayoutAssert.assertLaidOut(window, screen);
                // A key without a text is shown as it is.
                assertThat(LayoutAssert.allText(window)).doesNotContain("main-menu-");
            }
            LayoutAssert.assertFitsPacket(new MainUiController(null, session, new MainView(session)).render(shown), page);
        }
        assertThat(LayoutAssert.actions(view(Screen.WIDE)))
                .containsAll(Arrays.stream(Destination.values()).map(d -> "action:open:" + d.name()).toList());
    }

    private VNode view(Screen screen) {
        return new MainView(session).window(model(), screen);
    }

    private MainModel model() {
        return (MainModel) session.activeUiSession().model();
    }

    private void press(String action) {
        MenuResult result = new MenuResult();
        result.token = session.activeUiSession().token();
        result.result = action;
        session.activeUiSession().handle(result);
    }
}
