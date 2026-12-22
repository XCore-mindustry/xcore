package org.xcore.plugin.ui;

import lombok.RequiredArgsConstructor;
import mindustry.ui.builder.MenuResult;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.ui.flow.ActiveMenuScreen;
import org.xcore.plugin.ui.flow.MenuMode;
import org.xcore.ui.UiPackets;
import org.xcore.ui.VNode;
import org.xcore.ui.VNodeCompiler;

import java.util.concurrent.atomic.AtomicLong;

/** Manages persistent menu screens and routes builder replies by the dialog token. */
@RequiredArgsConstructor
final class MenuBuilderDialogs {
    private final MenuService menus;
    private final MindustryMenuGateway gateway;

    /**
     * Tokens of built screens. UI sessions count theirs up from one, so a negative one is never
     * taken for theirs, nor theirs for it.
     */
    private static final AtomicLong BUILT_TOKENS = new AtomicLong();

    /**
     * Shows {@code screen} as a dialog the client builds from {@code tree}, in place of the one
     * the menu builder has on the screen. The dialog stays until it is replaced or told to go.
     *
     * @return false when the tree is too large for a packet, and nothing was shown
     */
    boolean showBuilt(Session session, ActiveMenuScreen screen, VNode tree) {
        var compiled = new VNodeCompiler(menus.resolverFor(session)).compile(tree);
        if (!UiPackets.fits(compiled)) {
            return false;
        }

        // The dialog of a UI session, if there is one, is the one replaced.
        session.clearActiveUiSession();
        var built = screen.built(tree, BUILT_TOKENS.decrementAndGet());
        session.setActiveScreen(built);
        menus.notifyMenuOpened(session);
        gateway.menuBuilder(session.player, menus.getMenuBuilderId(), built.token(), null, false, true, true, compiled);
        return true;
    }

    void handle(Session session, MenuResult result) {
        if (session.hasActiveUiSession()) {
            var uiSession = session.activeUiSession();
            boolean currentWindow = result.token == 0 || result.token == uiSession.token();
            if (currentWindow && !result.wasCancelled()) {
                // Whether the client still reports a close is the UI session's to know; the time of
                // the press is what keeps its dialog counted as open once it no longer does.
                session.markUiPressed();
                if (goHome(session, result)) return;
            }
            // A close the client reports ends the session, which clears it here through its gateway.
            uiSession.handle(result);
            return;
        }

        var screen = session.activeScreen();
        if (screen != null && screen.isBuilt()) {
            // A dialog that was replaced reports it as a cancel, under its own token.
            if (result.token != screen.token()) return;
            if (result.wasCancelled()) {
                session.setHome(null);
                menus.onMenuOption(session, -1);
            } else {
                session.markUiPressed();
                if (goHome(session, result)) return;
                onBuiltOption(session, screen, optionOf(screen, result.result));
            }
            return;
        }
        // From a built screen that is no longer the open one.
        if (result.token < 0) return;

        if (result.wasCancelled()) {
            menus.onMenuOption(session, -1);
            return;
        }

        int option = optionOf(screen, result.result);
        if (option >= 0) {
            menus.onMenuOption(session, option);
        }
    }

    /** Whether the press was on the {@link HomeStrip}; it leads out of any menu alike. */
    private static boolean goHome(Session session, MenuResult result) {
        Runnable home = session.home();
        if (home == null || !HomeStrip.ACTION.equals(result.result)) return false;
        home.run();
        return true;
    }

    /** The button {@code result} names, by its number or by its action; -1 when it names none. */
    private static int optionOf(ActiveMenuScreen screen, String result) {
        if (result == null) return -1;
        try {
            return Integer.parseInt(result);
        } catch (NumberFormatException ignored) {
        }
        return screen == null ? -1 : screen.actionIds().indexOf(result);
    }

    /**
     * A press on a built screen. Its dialog does not close on a press, so what becomes of it is
     * decided here, once the action has run.
     */
    private void onBuiltOption(Session session, ActiveMenuScreen screen, int option) {
        if (option < 0 || option >= screen.actionCount()) return;

        menus.runAction(session, screen, option);

        // The action showed another screen, or closed this one.
        if (session.activeScreen() != screen) return;

        if (session.hasActiveUiSession()) {
            // A UI session's dialog took its place.
            session.clearActiveScreen();
            return;
        }

        if (screen.mode() != MenuMode.FOLLOW_UP) {
            if (session.player != null) gateway.hideMenuBuilder(session.player, menus.getMenuBuilderId());
            session.clearActiveScreen();
            menus.notifyMenuClosed(session);
            return;
        }

        // A follow-up stays open; while a prompt is over it, it is left as it is.
        if (session.activePrompt() == null) {
            rearm(session, screen);
        }
    }

    /**
     * Sends the dialog of {@code screen} anew. The client reports that a dialog was closed only
     * until its first press, so one that stays after a press would count as open for good.
     */
    void rearm(Session session, ActiveMenuScreen screen) {
        if (session.player == null || session.player.con == null) return;
        var fresh = screen.built(screen.tree(), BUILT_TOKENS.decrementAndGet());
        session.setActiveScreen(fresh);
        gateway.menuBuilder(session.player, menus.getMenuBuilderId(), fresh.token(), null, false, true, true,
                new VNodeCompiler(menus.resolverFor(session)).compile(screen.tree()));
    }
}
