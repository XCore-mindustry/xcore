package org.xcore.plugin.ui;

import io.avaje.inject.PostConstruct;
import jakarta.inject.Provider;
import jakarta.inject.Singleton;
import mindustry.ui.Menus;
import mindustry.ui.builder.MenuResult;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.ui.flow.ActiveMenuPrompt;
import org.xcore.plugin.ui.flow.ActiveMenuScreen;
import org.xcore.plugin.ui.flow.MenuAction;
import org.xcore.plugin.ui.flow.MenuButton;
import org.xcore.plugin.ui.flow.MenuFlow;
import org.xcore.plugin.ui.flow.MenuMode;
import org.xcore.plugin.ui.flow.MenuPrompt;
import org.xcore.plugin.ui.flow.MenuRenderContext;
import org.xcore.plugin.ui.flow.MenuScreen;
import org.xcore.plugin.ui.flow.MenuScreenToUiAdapter;
import org.xcore.plugin.ui.route.MenuRoute;
import org.xcore.plugin.ui.route.RoutedMenuFlow;
import org.xcore.plugin.ui.kit.Texts;
import org.xcore.ui.LocalizerResolver;
import org.xcore.ui.UiPackets;
import org.xcore.ui.VNode;
import org.xcore.ui.VNodeCompiler;
import org.xcore.ui.runtime.UiController;
import org.xcore.ui.runtime.UiSession;

import java.util.List;
import java.util.function.Consumer;

@Singleton
public class MenuService {

    private final Provider<SessionService> sessionService;
    private final MindustryMenuGateway gateway;
    private final MenuBuilderDialogs dialogs;
    private final MenuFlowDispatcher flows = new MenuFlowDispatcher(this);
    private final List<MenuLifecycleListener> listeners = new java.util.concurrent.CopyOnWriteArrayList<>();

    private int globalMenuId = 0;
    private int globalTextId = 0;
    private int globalMenuBuilderId = -1;

    public boolean hasMenuBuilder() {
        return globalMenuBuilderId >= 0;
    }

    public interface MenuLifecycleListener {
        default void onMenuOpened(Session session) {}
        default void onMenuClosed(Session session) {}
    }

    public MenuService(Provider<SessionService> sessionService, MindustryMenuGateway gateway) {
        this.sessionService = sessionService;
        this.gateway = gateway;
        this.dialogs = new MenuBuilderDialogs(this, gateway);
    }

    @PostConstruct
    public void init() {
        this.globalMenuId = Menus.registerMenu((player, option) -> {
            if (player == null) return;
            Session session = sessionService.get().get(player.uuid());
            onMenuOption(session, option);
        });

        this.globalTextId = Menus.registerTextInput((player, text) -> {
            if (player == null) return;
            Session session = sessionService.get().get(player.uuid());
            onTextInput(session, text);
        });

        this.globalMenuBuilderId = Menus.registerMenuBuilder((player, result) -> {
            if (player == null) return;
            Session session = sessionService.get().get(player.uuid());
            onMenuBuilderResult(session, result);
        });
    }

    public int getMenuId() {
        return globalMenuId;
    }

    public int getTextId() {
        return globalTextId;
    }

    public int getMenuBuilderId() {
        return globalMenuBuilderId;
    }

    public void addListener(MenuLifecycleListener listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    public void removeListener(MenuLifecycleListener listener) {
        if (listener != null) {
            listeners.remove(listener);
        }
    }

    public boolean isMenuOpen(Session session) {
        return session != null && session.hasActiveMenu();
    }

    void notifyMenuOpened(Session session) {
        if (session == null) return;
        for (MenuLifecycleListener listener : listeners) {
            try {
                listener.onMenuOpened(session);
            } catch (Throwable ignored) {
            }
        }
    }

    void notifyMenuClosed(Session session) {
        if (session == null) return;
        for (MenuLifecycleListener listener : listeners) {
            try {
                listener.onMenuClosed(session);
            } catch (Throwable ignored) {
            }
        }
    }

    public MenuBuilder builder(String uuid) {
        return new MenuBuilder(this, sessionService.get().get(uuid));
    }

    public MenuBuilder builder(Session session) {
        return new MenuBuilder(this, session);
    }

    public String[][] convertListToArray(List<List<String>> rows) {
        return rows.stream().map(innerList -> innerList.toArray(new String[0])).toArray(String[][]::new);
    }

    public void show(Session session, String title, String content, List<List<String>> rows, List<MenuAction> actions, MenuMode mode) {
        if (session == null || session.player == null || session.player.con == null) return;

        long version = session.nextUiVersion();
        var screen = ActiveMenuScreen.create(version, mode, actions);
        showNative(session, screen, title, content, rows);
    }

    public <TState> void show(Session session, MenuScreen screen, MenuFlow<TState> flow, TState state) {
        show(session, screen, flow, state, null);
    }

    public <TState> void show(Session session, MenuScreen screen, MenuFlow<TState> flow, TState state, MenuRoute route) {
        if (session == null || session.player == null || session.player.con == null) return;

        long version = session.nextUiVersion();
        List<MenuAction> actions = screen.toActions();
        List<String> actionIds = screen.rows().stream()
                .flatMap(row -> row.stream().map(MenuButton::actionId))
                .toList();
        var active = ActiveMenuScreen.create(version, screen.mode(), actions, flow, state, actionIds, route);
        VNode window = MenuScreenToUiAdapter.toVNode(screen);
        if (hasMenuBuilder() && dialogs.showBuilt(session, active,
                session.home() == null ? window : HomeStrip.over(window, session))) {
            return;
        }
        // Not built: the client's own dialog shows it, and what the builder has on the screen
        // goes, a UI session's dialog included, or it would stay open under it and be answered for.
        if (session.hasActiveUiSession() || (session.activeScreen() != null && session.activeScreen().isBuilt())) {
            gateway.hideMenuBuilder(session.player, globalMenuBuilderId);
            session.clearActiveUiSession();
        }
        showNative(session, active, screen.title(), screen.content(), screen.toTextRows());
    }

    private void showNative(Session session, ActiveMenuScreen screen, String title, String content, List<List<String>> rows) {
        session.setActiveScreen(screen);
        notifyMenuOpened(session);
        String[][] buttons = convertListToArray(rows);
        if (screen.mode() == MenuMode.FOLLOW_UP) {
            gateway.followUpMenu(session.player, globalMenuId, title, content, buttons);
        } else {
            gateway.menu(session.player, globalMenuId, title, content, buttons);
        }
    }

    public void showUi(Session session, VNode node, String title) {
        if (session == null || session.player == null || session.player.con == null) return;

        long version = session.nextUiVersion();
        notifyMenuOpened(session);

        VNodeCompiler compiler = new VNodeCompiler(resolverFor(session));
        var compiled = UiPackets.requireFits(compiler.compile(node), "dialog");
        gateway.menuBuilder(session.player, globalMenuBuilderId, version, title, true, true, false, compiled);
    }

    /** Takes {@code screen} off the client's screen, if it is one that stays there. */
    private void hide(Session session, ActiveMenuScreen screen) {
        if (session.player == null || screen == null) return;
        if (screen.isBuilt()) {
            gateway.hideMenuBuilder(session.player, globalMenuBuilderId);
        } else if (screen.mode() == MenuMode.FOLLOW_UP) {
            gateway.hideFollowUpMenu(session.player, globalMenuId);
        }
    }

    public <M, E> UiSession<M, E> openUi(Session session, UiController<M, E> controller, M initialModel) {
        return openUi(session, controller, initialModel, false);
    }

    /**
     * @param fillScreen whether the client's dialog takes the whole screen. A dialog that does not
     *                   is as large as its content asks and is cut off where the screen ends; one
     *                   that does gives the content the screen it has, so scroll panes shrink to fit.
     */
    public <M, E> UiSession<M, E> openUi(Session session, UiController<M, E> controller, M initialModel,
                                         boolean fillScreen) {
        if (session == null || session.player == null || session.player.con == null) return null;

        session.nextUiVersion();
        // The session's dialog takes the place of a built screen, which is then no longer open:
        // its flow is told so, as the client will not report the close of a dialog it replaced.
        ActiveMenuScreen replaced = session.activeScreen();
        if (replaced != null && replaced.isBuilt()) {
            if (replaced.hasFlow()) {
                flows.close(replaced, session);
            }
            if (session.activeScreen() == replaced) {
                session.clearActiveScreen();
            }
        }
        notifyMenuOpened(session);

        UiController<M, E> shown = session.home() == null ? controller : new HomeStrip<>(controller, session);
        return new MenuUiDelivery(session, gateway, this::getMenuBuilderId, fillScreen, this::notifyMenuClosed)
                .open(shown, initialModel, resolverFor(session));
    }

    /**
     * Runs {@code open}, which opens a menu out of the main one. That menu, and any reached from
     * it, has a way back on top that runs {@code home}, however deep the player went.
     */
    public void openFrom(Session session, Runnable home, Runnable open) {
        session.clearHistory();
        session.clearRouteHistory();
        session.setHome(home);
        open.run();
    }

    public LocalizerResolver resolverFor(Session session) {
        if (session == null || session.locale() == null) {
            return LocalizerResolver.IDENTITY;
        }
        return Texts.resolver(session::locale);
    }

    public <TState> void renderFlow(Session session, MenuFlow<TState> flow) {
        TState state = session.getDraft(flow.stateType());
        renderFlow(session, flow, state, null);
    }

    public <TState> void renderFlow(Session session, MenuFlow<TState> flow, TState state, MenuRoute route) {
        var context = new MenuRenderContext<>(this, session, flow, state, route);
        MenuScreen screen = flow.render(context);
        show(session, screen, flow, state, route);
    }

    public void registerRoute(RoutedMenuFlow<?> flow) {
        flows.registerRoute(flow);
    }

    public void renderRoute(Session session, MenuRoute route) {
        flows.renderRoute(session, route);
    }

    public void openRoute(Session session, MenuRoute route) {
        if (session == null || route == null) return;

        var activeScreen = session.activeScreen();
        if (activeScreen != null && activeScreen.hasRoute()) {
            session.pushRouteHistory(activeScreen.route());
        }

        renderRoute(session, route);
    }

    public boolean goBack(Session session) {
        if (session == null) {
            return false;
        }

        var activeScreen = session.activeScreen();
        if (session.hasRouteHistory() && (activeScreen == null || activeScreen.hasRoute())) {
            hideBeforeNext(session, activeScreen);
            renderRoute(session, session.popRouteHistory());
            return true;
        }

        Runnable previousMenu = session.popHistory();
        if (previousMenu != null) {
            hideBeforeNext(session, activeScreen);
            session.clearActivePrompt();
            session.textHandler = null;
            session.actions.clear();
            if (session.activeScreen() == activeScreen) {
                session.clearActiveScreen();
            }
            previousMenu.run();
            return true;
        }

        return false;
    }

    /**
     * Makes room for the menu that comes next. A built screen needs none: the next dialog
     * replaces it, and hiding it first would only make the two flicker.
     */
    private void hideBeforeNext(Session session, ActiveMenuScreen screen) {
        if (screen != null && !screen.isBuilt()) {
            hide(session, screen);
        }
    }

    public void hideFollowUp(Session session) {
        if (session == null || session.player == null) return;
        var screen = session.activeScreen();
        if (screen != null && screen.mode() == MenuMode.FOLLOW_UP) {
            hide(session, screen);
        }
        if (session.activeScreen() == screen) {
            session.clearActiveScreen();
        }
        notifyMenuClosed(session);
    }

    public void close(Session session) {
        if (session == null) return;
        closeScreen(session, session.activeScreen(), true);
    }

    private void closeScreen(Session session, ActiveMenuScreen screen, boolean hideDialog) {
        session.clearActivePrompt();
        session.textHandler = null;
        session.actions.clear();

        if (hideDialog) hide(session, screen);
        if (screen != null && screen.hasFlow()) {
            flows.close(screen, session);
        }
        if (session.activeScreen() == screen) {
            session.clearActiveScreen();
        }
        notifyMenuClosed(session);
    }

    public void openUri(Session session, String uri) {
        if (session == null || session.player == null || session.player.con == null) return;
        gateway.openUri(session.player, uri);
    }

    public void copyToClipboard(Session session, String text) {
        if (session == null || session.player == null || session.player.con == null) return;
        gateway.copyToClipboard(session.player, text);
    }

    void showRaw(Session session, int menuId, String title, String content, List<List<String>> rows) {
        if (session == null || session.player == null || session.player.con == null) return;
        gateway.menu(session.player, menuId, title, content, convertListToArray(rows));
    }

    public void openTextPrompt(Session session, String title, String content, int length, String def, boolean numeric, Consumer<String> onSubmit, Runnable onCancel) {
        if (session == null || session.player == null || session.player.con == null) return;

        long version = session.nextUiVersion();
        var prompt = ActiveMenuPrompt.create(version, globalTextId, onSubmit, onCancel);
        session.setActivePrompt(prompt);
        notifyMenuOpened(session);

        gateway.textInput(session.player, globalTextId, title, content, length, def, numeric);
    }

    public void openPrompt(Session session, MenuPrompt prompt, Consumer<String> onSubmit, Runnable onCancel) {
        openTextPrompt(session, prompt.title(), prompt.content(), prompt.length(), prompt.defaultValue(), prompt.numeric(), onSubmit, onCancel);
    }

    public <TState> void openPrompt(Session session, MenuFlow<TState> flow, TState state, MenuPrompt prompt) {
        if (session == null || session.player == null || session.player.con == null) return;

        long version = session.nextUiVersion();
        MenuRoute route = session.activeScreen() != null ? session.activeScreen().route() : null;
        var active = ActiveMenuPrompt.create(version, globalTextId, null, null, flow, state, prompt.promptId(), route);
        session.setActivePrompt(active);
        notifyMenuOpened(session);

        gateway.textInput(session.player, globalTextId, prompt.title(), prompt.content(), prompt.length(), prompt.defaultValue(), prompt.numeric());
    }

    // Package-private for testing
    void onMenuOption(Session session, int option) {
        if (session == null || session.data == null) return;

        var screen = session.activeScreen();
        if (screen != null) {
            if (option == -1) {
                closeScreen(session, screen, !screen.isBuilt());
                return;
            }
            if (option >= 0 && option < screen.actionCount()) {
                runAction(session, screen, option);
                if (session.activeScreen() == screen && screen.mode() != MenuMode.FOLLOW_UP) {
                    session.clearActiveScreen();
                    notifyMenuClosed(session);
                }
            }
            return;
        }

        if (option >= 0 && option < session.actions.size()) {
            session.actions.get(option).run();
        }
    }

    void runAction(Session session, ActiveMenuScreen screen, int option) {
        if (screen.hasFlow()) {
            flows.action(screen, session, option);
        } else {
            screen.runAction(option);
        }
    }

    void onMenuBuilderResult(Session session, MenuResult result) {
        if (session == null || session.data == null || result == null) return;

        dialogs.handle(session, result);
    }

    // Package-private for testing
    void onTextInput(Session session, String text) {
        if (session == null || session.data == null) return;

        var prompt = session.activePrompt();
        if (prompt != null) {
            var under = session.activeScreen();
            session.clearActivePrompt();
            notifyMenuClosed(session);
            if (prompt.hasFlow()) {
                flows.prompt(prompt, session, text);
            } else {
                if (text == null) {
                    prompt.cancel();
                } else {
                    prompt.submit(text);
                }
            }
            // A follow-up the prompt was opened over, when the answer showed nothing in its place.
            if (under != null && under.isBuilt() && session.activeScreen() == under
                    && session.activePrompt() == null && !session.hasActiveUiSession()) {
                dialogs.rearm(session, under);
            }
            return;
        }

        if (text == null) {
            session.textHandler = null;
        } else if (session.textHandler != null) {
            var handler = session.textHandler;
            session.textHandler = null;
            handler.accept(text);
        }
    }
}
