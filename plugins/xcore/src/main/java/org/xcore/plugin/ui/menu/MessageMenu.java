package org.xcore.plugin.ui.menu;

import io.avaje.inject.PostConstruct;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.bson.types.ObjectId;
import org.xcore.plugin.common.CustomGatherers;
import org.xcore.plugin.common.PLog;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.model.PrivateMessage;
import org.xcore.plugin.service.PrivateMessageService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.ui.MenuService;
import org.xcore.plugin.ui.route.MenuRoute;

import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.function.Consumer;

@Singleton
public class MessageMenu extends Menu {

    private final PrivateMessageService privateMessageService;
    private final Async async;
    private final MenuService menuService;

    @Inject
    public MessageMenu(TomlSecretsConfig secretsConfig,
                       SessionService sessionService,
                       PrivateMessageService privateMessageService,
                       MenuService menuService,
                       Async async) {
        super(secretsConfig, sessionService);
        this.privateMessageService = privateMessageService;
        this.menuService = menuService;
        this.async = async;
    }

    @PostConstruct
    public void init() {
        menuService.registerRoute(new MessageFlows.InboxFlow(this, privateMessageService));
        menuService.registerRoute(new MessageFlows.BlockedFlow(this, privateMessageService));
        menuService.registerRoute(new MessageFlows.DetailsFlow(this, privateMessageService));
    }

    public void inbox(String uuid, int page) {
        Session session = sessionService.get(uuid);
        if (session == null || session.data == null) return;
        session.clear();

        loadInbox(session, page, false);
    }

    void loadInbox(Session session, int page, boolean back) {
        await(session, privateMessageService.inbox(session.data.uuid, page), inbox -> {
            if (back) session.popRouteHistory();
            session.setDraft(PrivateMessageService.InboxPage.class, inbox);
            menuService.renderRoute(session, MenuRoute.of(MessageFlows.ROUTE_INBOX)
                    .withParam("page", String.valueOf(inbox.page())));
        });
    }

    void back(Session session) {
        var previous = session.routeHistory.peekLast();
        if (previous != null && MessageFlows.ROUTE_INBOX.equals(previous.id())) {
            loadInbox(session, previous.intParam("page", 1), true);
        } else {
            menuService.goBack(session);
        }
    }

    public void blocked(String uuid, int page) {
        Session session = sessionService.get(uuid);
        if (session == null || session.data == null) return;
        session.clear();
        loadBlocked(session, page, null);
    }

    void loadBlocked(Session session, int page, MenuRoute previous) {
        await(session, privateMessageService.listBlocked(session), players -> {
            session.pushRouteHistory(previous);
            int limit = Math.max(1, secretsConfig.pagination.privateMessagesPerPage);
            var pagination = CustomGatherers.calculatePagination(players.size(), limit);
            int validPage = Math.max(1, pagination.clampPage(page));
            int start = (validPage - 1) * limit;
            var items = List.copyOf(players.subList(start, Math.min(start + limit, players.size())));
            session.setDraft(MessageFlows.BlockedState.class, new MessageFlows.BlockedState(
                    validPage, Math.max(1, pagination.totalPages()), players.size(), items));
            menuService.renderRoute(session, MenuRoute.of(MessageFlows.ROUTE_BLOCKED)
                    .withParam("page", String.valueOf(validPage)));
        });
    }

    public void details(String uuid, ObjectId messageId, int returnPage) {
        Session session = sessionService.get(uuid);
        if (session == null || session.data == null) return;
        session.clear();
        loadDetails(session, messageId, returnPage, null);
    }

    void loadDetails(Session session, ObjectId id, int returnPage, MenuRoute previous) {
        String uuid = session.data.uuid;
        await(session, privateMessageService.getMessage(id, uuid), message -> {
            Consumer<PrivateMessage> show = current -> {
                session.pushRouteHistory(previous);
                session.setDraft(MessageFlows.DetailsState.class, new MessageFlows.DetailsState(current, returnPage));
                menuService.renderRoute(session, MenuRoute.of(MessageFlows.ROUTE_DETAILS)
                        .withParam("messageId", id.toHexString())
                        .withParam("returnPage", String.valueOf(returnPage)));
            };
            if (message == null || message.readAt > 0) {
                show.accept(message);
                return;
            }
            await(session, privateMessageService.markRead(message, uuid), show);
        });
    }

    <T> void await(Session session, CompletionStage<T> stage, Consumer<T> action) {
        String uuid = session.data.uuid;
        long version = session.nextUiVersion();
        async.onMain(stage, (value, error) -> {
            if (session.uiVersion() != version || sessionService.get(uuid) != session) return;
            if (error != null) {
                PLog.err("Failed to load private messages for " + uuid, error);
                session.locale().send("error-processing-request");
                return;
            }
            action.accept(value);
        });
    }
}
