package org.xcore.plugin.ui;

import jakarta.inject.Provider;
import mindustry.gen.Player;
import mindustry.net.NetConnection;
import mindustry.ui.builder.MenuResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionFixture;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.ui.flow.MenuButton;
import org.xcore.plugin.ui.flow.MenuScreen;
import org.xcore.ui.Text;
import org.xcore.ui.Ui;
import org.xcore.ui.VNode;
import org.xcore.ui.runtime.ControllerContext;
import org.xcore.ui.runtime.UiController;
import org.xcore.ui.runtime.UpdateResult;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MenuServiceUiTest {

    private MindustryMenuGateway gateway;
    private MenuService menuService;
    private Session session;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        gateway = mock(MindustryMenuGateway.class);
        Provider<SessionService> sessionServiceProvider = mock(Provider.class);
        menuService = new MenuService(sessionServiceProvider, gateway);

        Player player = Player.create();
        player.name = "TestPlayer";
        player.con = mock(NetConnection.class);

        PlayerData data = new PlayerData("test-uuid", true);
        session = SessionFixture.create(player, data, menuService);
    }

    @Test
    @DisplayName("showUi transmits compiled NodeBuilder via gateway.menuBuilder")
    void showUi_transmitsCompiledNodeBuilder() {
        VNode root = Ui.table(t -> {
            t.label(Text.raw("Modern v160 Dialog"));
            t.row();
            t.button(Text.raw("Confirm"), "act:confirm", null);
        });

        menuService.showUi(session, root, "Test Title");

        verify(gateway).menuBuilder(eq(session.player), eq(menuService.getMenuBuilderId()), eq(1L), eq("Test Title"), eq(true), eq(true), eq(false), any());
        assertThat(session.activeScreen()).isNull();
    }

    /** A controller with one fixed screen. */
    private static final class StaticController implements UiController<String, String> {
        @Override
        public UpdateResult<String> update(String model, String event, ControllerContext context) {
            return UpdateResult.of(model);
        }

        @Override
        public String parseEvent(MenuResult result) {
            return "event";
        }

        @Override
        public VNode render(String model) {
            return Ui.table(t -> t.label(Text.raw("Guide")));
        }
    }

    @Test
    @DisplayName("openUi opens a dialog sized by its content unless asked to fill the screen")
    void openUi_passesFillScreenToTheClient() {
        menuService.openUi(session, new StaticController(), "model");
        verify(gateway).menuBuilder(eq(session.player), eq(menuService.getMenuBuilderId()), anyLong(), isNull(),
                eq(false), eq(true), eq(false), any());

        menuService.openUi(session, new StaticController(), "model", true);
        verify(gateway).menuBuilder(eq(session.player), eq(menuService.getMenuBuilderId()), anyLong(), isNull(),
                eq(false), eq(true), eq(true), any());
    }

    @Test
    @DisplayName("a menu reached from the main one leads back to it, and so do the menus behind it")
    void openFrom_leadsBackFromAnyDepth() {
        AtomicInteger returned = new AtomicInteger();
        session.pushHistory(() -> { });
        menuService.openFrom(session, returned::incrementAndGet,
                () -> menuService.openUi(session, new StaticController(), "model", true));
        assertThat(session.hasHistory()).isFalse();
        press(HomeStrip.ACTION);
        assertThat(returned).hasValue(1);

        // A dialog behind it, then a flow's screen: the same way back.
        menuService.openUi(session, new StaticController(), "deeper", true);
        press(HomeStrip.ACTION);
        assertThat(returned).hasValue(2);

        // The player leaves the menus: what a command opens next is on its own.
        press(null);
        menuService.openUi(session, new StaticController(), "model", true);
        press(HomeStrip.ACTION);
        assertThat(returned).hasValue(2);
    }

    @Test
    @DisplayName("the way back lapses when nothing has been pressed for a while")
    void openFrom_lapses() {
        AtomicLong now = new AtomicLong(1_000_000L);
        session.useClock(now::get);
        menuService.openFrom(session, () -> { }, () -> { });
        assertThat(session.home()).isNotNull();
        now.addAndGet(Session.UNREPORTED_MENU_TIMEOUT_MILLIS);

        // A press in the menu a command opened since does not bring it back.
        menuService.openUi(session, new StaticController(), "model", true);
        press("action:any");
        assertThat(session.home()).isNull();
    }

    private void press(String action) {
        MenuResult result = new MenuResult();
        result.token = session.activeUiSession().token();
        result.result = action;
        menuService.onMenuBuilderResult(session, result);
    }

    @Test
    @DisplayName("onMenuBuilderResult triggers corresponding action when index is passed")
    void onMenuBuilderResult_triggersAction() {
        AtomicBoolean actionRan = new AtomicBoolean(false);
        org.xcore.plugin.ui.flow.MenuAction action = new org.xcore.plugin.ui.flow.MenuAction.CallbackAction(() -> actionRan.set(true));

        menuService.show(session, "Title", "Content", List.of(List.of("Click Me")), List.of(action), org.xcore.plugin.ui.flow.MenuMode.NORMAL);

        MenuResult result = new MenuResult();
        result.result = "0";

        menuService.onMenuBuilderResult(session, result);

        assertThat(actionRan.get()).isTrue();
    }

    @Test
    @DisplayName("onMenuBuilderResult closes menu cleanly on cancel")
    void onMenuBuilderResult_closesMenuOnCancel() {
        org.xcore.plugin.ui.flow.MenuAction noop = new org.xcore.plugin.ui.flow.MenuAction.CallbackAction(() -> {});
        menuService.show(session, "Title", "Content", List.of(List.of("Click Me")), List.of(noop), org.xcore.plugin.ui.flow.MenuMode.NORMAL);
        assertThat(session.activeScreen()).isNotNull();

        MenuResult cancelled = new MenuResult();
        cancelled.result = null; // cancelled dialog

        menuService.onMenuBuilderResult(session, cancelled);

        assertThat(session.activeScreen()).isNull();
    }

    @Test
    @DisplayName("resolverFor delegates to session.locale().format")
    void resolverFor_delegatesToSessionLocale() {
        org.xcore.ui.LocalizerResolver resolver = menuService.resolverFor(session);
        assertThat(resolver).isNotNull();
    }
}
