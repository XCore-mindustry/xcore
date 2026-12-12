package org.xcore.plugin.ui.menu;

import org.bson.types.ObjectId;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.PrivateMessage;
import org.xcore.plugin.service.PrivateMessageService;
import org.xcore.plugin.service.PrivateMessageService.InboxPage;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.ui.flow.BaseMenuFlow;
import org.xcore.plugin.ui.flow.MenuButton;
import org.xcore.plugin.ui.flow.MenuGrid;
import org.xcore.plugin.ui.flow.MenuPrompt;
import org.xcore.plugin.ui.flow.MenuRenderContext;
import org.xcore.plugin.ui.flow.MenuScreen;
import org.xcore.plugin.ui.route.MenuRoute;

import java.util.List;

import static com.ospx.flubundle.Bundle.args;

final class MessageFlows {

    static final String ROUTE_INBOX = "message.inbox";
    static final String ROUTE_BLOCKED = "message.blocked";
    static final String ROUTE_DETAILS = "message.details";

    private static final String PROMPT_REPLY = "private-message-reply";
    private static final String PROMPT_COMPOSE_TARGET = "private-message-compose-target";
    private static final String PROMPT_COMPOSE_BODY = "private-message-compose-body";

    private MessageFlows() {
    }

    private abstract static class LoadedFlow<T> extends BaseMenuFlow<T> {
        final MessageMenu menu;

        LoadedFlow(String route, Class<T> type, MessageMenu menu) {
            super(route, type);
            this.menu = menu;
            action("back", ctx -> menu.back(ctx.session()));
        }

        @Override
        public T createState(Session session, MenuRoute route, T loaded) {
            return loaded;
        }
    }

    static final class InboxFlow extends LoadedFlow<InboxPage> {
        InboxFlow(MessageMenu menu, PrivateMessageService service) {
            super(ROUTE_INBOX, InboxPage.class, menu);
            action("previous", ctx -> menu.loadInbox(ctx.session(), ctx.state().page() - 1, false));
            action("next", ctx -> menu.loadInbox(ctx.session(), ctx.state().page() + 1, false));
            action("compose", ctx -> promptCompose(menu, service, menu.getUuid(ctx.session()),
                    () -> menu.loadInbox(ctx.session(), ctx.state().page(), false)));
            action("blocked", ctx -> menu.loadBlocked(ctx.session(), 1, ctx.route()));
            actionPrefix("message:", (ctx, id) ->
                    menu.loadDetails(ctx.session(), new ObjectId(id), ctx.state().page(), ctx.route()));
        }

        @Override
        public MenuScreen render(MenuRenderContext<InboxPage> context) {
            Session session = context.session();
            InboxPage inbox = context.state();
            int validPage = inbox.page();
            var grid = new MenuGrid();
            var pagingRow = new java.util.ArrayList<MenuButton>();
            if (validPage > 1) {
                pagingRow.add(MenuButton.of(session.locale().t("previous"), "previous"));
            }
            if (validPage < inbox.pages()) {
                pagingRow.add(MenuButton.of(session.locale().t("next"), "next"));
            }
            if (!pagingRow.isEmpty()) {
                grid.row(pagingRow.toArray(new MenuButton[0]));
            }

            for (PrivateMessage message : inbox.messages()) {
                String text = session.locale().t(
                        message.readAt > 0 ? "private-message-menu-entry-read" : "private-message-menu-entry-unread",
                        args(
                                "author", message.fromName,
                                "pid", message.fromPid,
                                "message", preview(message.message),
                                "time", menu.formatTime(message.createdModelTime, session)
                        )
                );
                grid.row(MenuButton.of(text, "message:" + message.id.toHexString()));
            }

            grid.row(
                    MenuButton.of(session.locale().t("private-message-compose"), "compose"),
                    MenuButton.of(session.locale().t("private-message-blocked"), "blocked")
            );

            grid.defaultNavigation(session, session.locale());

            return MenuScreen.normal(
                    session.locale().t("private-message-menu-title"),
                    session.locale().t(inbox.messages().isEmpty() ? "private-message-menu-empty" : "private-message-menu-content", args(
                            "page", validPage,
                            "total", inbox.pages(),
                            "unread", inbox.unread()
                    )),
                    grid.build()
            );
        }
    }

    static final class DetailsFlow extends LoadedFlow<DetailsState> {
        DetailsFlow(MessageMenu menu, PrivateMessageService service) {
            super(ROUTE_DETAILS, DetailsState.class, menu);
            action("reply", ctx -> ctx.openPrompt(new MenuPrompt(
                    PROMPT_REPLY,
                    ctx.locale().t("private-message-reply-title"),
                    ctx.locale().t("private-message-reply-message", args("pid", ctx.state().message.fromPid)),
                    menu.secretsConfig.messages.privateMessages.maxLength, "", false)));
            action("delete", ctx -> {
                Session session = ctx.session();
                menu.await(session, service.softDelete(ctx.state().message.id, session.data.uuid), deleted -> {
                    if (session.hasRouteHistory()) menu.back(session);
                    else menu.loadInbox(session, ctx.state().returnPage, false);
                });
            });
            action("toggle-block", ctx -> {
                Session session = ctx.session();
                int pid = ctx.state().message.fromPid;
                var change = ctx.state().blocked(session) ? service.unblock(session, pid) : service.block(session, pid);
                menu.await(session, change, ignored -> ctx.render());
            });
            onPrompt(PROMPT_REPLY, prompt -> {
                var ctx = prompt.renderContext();
                menu.await(ctx.session(), service.send(ctx.session(), ctx.state().message.fromPid, prompt.text()),
                        ignored -> ctx.render());
            }, MenuRenderContext::render);
        }

        @Override
        public MenuScreen render(MenuRenderContext<DetailsState> context) {
            Session session = context.session();
            PrivateMessage message = context.state().message;
            if (message == null) return notFoundScreen(session);

            var grid = new MenuGrid();
            grid.row(
                    MenuButton.of(session.locale().t("reply"), "reply"),
                    MenuButton.of(session.locale().t("delete"), "delete")
            );
            grid.row(MenuButton.of(
                    session.locale().t(context.state().blocked(session) ? "private-message-unblock" : "private-message-block"),
                    "toggle-block"
            ));
            grid.defaultNavigation(session, session.locale());

            return MenuScreen.normal(
                    session.locale().t("private-message-details-title"),
                    session.locale().t("private-message-details-content", args(
                            "author", message.fromName,
                            "pid", message.fromPid,
                            "time", menu.formatTime(message.createdModelTime, session),
                            "message", message.message,
                            "status", session.locale().t(message.readAt > 0 ? "private-message-status-read" : "private-message-status-unread")
                    )),
                    grid.build()
            );
        }
    }

    static final class BlockedFlow extends LoadedFlow<BlockedState> {
        BlockedFlow(MessageMenu menu, PrivateMessageService service) {
            super(ROUTE_BLOCKED, BlockedState.class, menu);
            action("previous", ctx -> menu.loadBlocked(ctx.session(), ctx.state().page - 1, null));
            action("next", ctx -> menu.loadBlocked(ctx.session(), ctx.state().page + 1, null));
            actionPrefix("unblock:", (ctx, pid) ->
                    menu.await(ctx.session(), service.unblock(ctx.session(), Integer.parseInt(pid)),
                            ignored -> menu.loadBlocked(ctx.session(), ctx.state().page, null)));
        }

        @Override
        public MenuScreen render(MenuRenderContext<BlockedState> context) {
            Session session = context.session();
            var blocked = context.state();
            int validPage = blocked.page;
            var grid = new MenuGrid();
            var pagingRow = new java.util.ArrayList<MenuButton>();
            if (validPage > 1) {
                pagingRow.add(MenuButton.of(session.locale().t("previous"), "previous"));
            }
            if (validPage < blocked.pages) {
                pagingRow.add(MenuButton.of(session.locale().t("next"), "next"));
            }
            if (!pagingRow.isEmpty()) {
                grid.row(pagingRow.toArray(new MenuButton[0]));
            }

            for (PlayerData playerData : blocked.players) {
                grid.row(MenuButton.of(
                        session.locale().t("private-message-blocked-entry", args("target", playerData.nickname, "pid", playerData.pid)),
                        "unblock:" + playerData.pid
                ));
            }

            grid.defaultNavigation(session, session.locale());

            return MenuScreen.normal(
                    session.locale().t("private-message-blocked-title"),
                    session.locale().t(blocked.count == 0 ? "private-message-blocked-empty" : "private-message-blocked-content", args(
                            "page", validPage,
                            "total", blocked.pages,
                            "count", blocked.count
                    )),
                    grid.build()
            );
        }
    }

    record BlockedState(int page, int pages, int count, List<PlayerData> players) {}

    record DetailsState(PrivateMessage message, int returnPage) {
        boolean blocked(Session session) {
            return session.data.blockedPrivateUuids != null && session.data.blockedPrivateUuids.contains(message.fromUuid);
        }
    }

    private static void promptCompose(MessageMenu menu, PrivateMessageService privateMessageService, String uuid, Runnable onBack) {
        Session session = menu.sessionService.get(uuid);
        if (session == null || session.data == null) return;

        session.menuService.openPrompt(session,
                new MenuPrompt(
                        PROMPT_COMPOSE_TARGET,
                        session.locale().t("private-message-compose-target-title"),
                        session.locale().t("private-message-compose-target-message"),
                        32,
                        session.lastPrivateTargetPid == null ? "" : "#" + session.lastPrivateTargetPid,
                        false),
                pidText -> handleComposeTarget(menu, privateMessageService, uuid, onBack, pidText),
                onBack);
    }

    private static void handleComposeTarget(MessageMenu menu,
                                             PrivateMessageService privateMessageService,
                                             String uuid,
                                             Runnable onBack,
                                             String pidText) {
        Session session = menu.sessionService.get(uuid);
        if (session == null || session.data == null) return;

        Integer targetPid = privateMessageService.parseMenuPid(pidText);
        if (targetPid == null) {
            session.locale().send("error-private-message-invalid-pid", args());
            onBack.run();
            return;
        }

        session.menuService.openPrompt(session,
                new MenuPrompt(
                        PROMPT_COMPOSE_BODY,
                        session.locale().t("private-message-compose-body-title"),
                        session.locale().t("private-message-compose-body-message", args("pid", "#" + targetPid)),
                        menu.secretsConfig.messages.privateMessages.maxLength,
                        "",
                        false),
                message -> menu.await(session, privateMessageService.send(session, targetPid, message),
                        ignored -> onBack.run()),
                onBack);
    }

    private static String preview(String message) {
        if (message == null) {
            return "";
        }
        return message.length() <= 40 ? message : message.substring(0, 37) + "...";
    }

    private static MenuScreen notFoundScreen(Session session) {
        return MenuScreen.normal(
                session.locale().t("private-message-details-title"),
                session.locale().t("error-private-message-not-found"),
                new MenuGrid().row(
                        MenuButton.of(session.locale().t("back"), "back"),
                        MenuButton.of(session.locale().t("close"), "close")
                ).build()
        );
    }
}
