package org.xcore.plugin.ui;

import org.xcore.plugin.session.Session;
import org.xcore.plugin.ui.flow.ActiveMenuPrompt;
import org.xcore.plugin.ui.flow.ActiveMenuScreen;
import org.xcore.plugin.ui.flow.MenuFlow;
import org.xcore.plugin.ui.flow.MenuRenderContext;
import org.xcore.plugin.ui.route.MenuRoute;
import org.xcore.plugin.ui.route.RoutedMenuFlow;

import java.util.HashMap;
import java.util.Map;

/** Resolves routes and dispatches callbacks with the state captured when the menu was shown. */
final class MenuFlowDispatcher {
    private final MenuService menus;
    private final Map<String, RoutedMenuFlow<?>> routedFlows = new HashMap<>();

    MenuFlowDispatcher(MenuService menus) {
        this.menus = menus;
    }

    void registerRoute(RoutedMenuFlow<?> flow) {
        RoutedMenuFlow<?> previous = routedFlows.putIfAbsent(flow.routeId(), flow);
        if (previous != null) {
            throw new IllegalStateException("Duplicate menu route id: " + flow.routeId());
        }
    }

    void renderRoute(Session session, MenuRoute route) {
        if (session == null || route == null) return;

        RoutedMenuFlow<?> flow = routedFlows.get(route.id());
        if (flow == null) {
            throw new IllegalArgumentException("Unknown menu route: " + route.id());
        }

        renderResolvedRoute(session, route, flow);
    }

    @SuppressWarnings("unchecked")
    void close(ActiveMenuScreen screen, Session session) {
        var flow = (MenuFlow<Object>) screen.flow();
        var state = screen.state();
        var context = new MenuRenderContext<>(menus, session, flow, state, screen.route());
        flow.onClose(context);
    }

    @SuppressWarnings("unchecked")
    void action(ActiveMenuScreen screen, Session session, int option) {
        var flow = (MenuFlow<Object>) screen.flow();
        var state = screen.state();
        var context = new MenuRenderContext<>(menus, session, flow, state, screen.route());
        String actionId = screen.actionIdAt(option);
        if (actionId != null) {
            flow.onAction(context, actionId);
        }
    }

    @SuppressWarnings("unchecked")
    void prompt(ActiveMenuPrompt prompt, Session session, String text) {
        var flow = (MenuFlow<Object>) prompt.flow();
        var state = prompt.state();
        var context = new MenuRenderContext<>(menus, session, flow, state, prompt.route());
        if (text == null) {
            flow.onPromptCancel(context, prompt.promptIdString());
        } else {
            flow.onPromptSubmit(context, prompt.promptIdString(), text);
        }
    }

    private <TState> void renderResolvedRoute(Session session, MenuRoute route, RoutedMenuFlow<TState> flow) {
        TState currentState = session.getDraft(flow.stateType());
        TState state = flow.createState(session, route, currentState);
        if (state != null) {
            session.setDraft(flow.stateType(), state);
        }

        menus.renderFlow(session, flow, state, route);
    }
}
