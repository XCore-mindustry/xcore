package org.xcore.plugin.ui.menu.messages;

import arc.util.Log;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.service.PrivateMessageService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.ui.MenuService;
import org.xcore.plugin.ui.menu.messages.MessagesModel.View;

import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.function.Consumer;

/** Entry point of the private messages dialog ({@code /inbox}). */
@Singleton
@RequiredArgsConstructor
public class MessageMenu {

    private final TomlSecretsConfig secretsConfig;
    private final SessionService sessions;
    private final PrivateMessageService messages;
    private final MenuService menuService;
    private final Async async;

    /** Opens the inbox once it has been read off the game thread. */
    public void inbox(Session session) {
        if (session == null || session.player == null || session.data == null) return;
        session.clear();
        open(session, messages.inbox(session.data.uuid, 1).thenApply(MessagesModel::of));
    }

    /** Opens the list of players whose messages the viewer does not take. */
    public void blocked(Session session) {
        if (session == null || session.player == null || session.data == null) return;
        session.clear();
        open(session, messages.inbox(session.data.uuid, 1).thenCombine(messages.listBlocked(session),
                (inbox, players) -> MessagesModel.of(inbox).open(View.BLOCKED).withBlocked(players)));
    }

    private void open(Session session, CompletionStage<MessagesModel> loading) {
        long requested = session.nextUiVersion();
        async.onMain(loading, (model, error) -> {
            // The player opened something else, or left, while this was loading.
            if (session.uiVersion() != requested || !live(session)) return;
            if (error != null) {
                Log.err("Failed to load private messages for " + session.data.uuid, error);
                session.locale().send("error-processing-request");
                return;
            }
            var limits = secretsConfig.messages.privateMessages;
            var controller = new MessagesUiController(this, messages, new MessagesView(session,
                    Math.max(1, secretsConfig.pagination.privateMessagesPerPage), limits.maxLength), session);
            menuService.openUi(session, controller, model, true);
        });
    }

    /** Hands the outcome of {@code work} to {@code then} on the game thread, while the player is still here. */
    <T> void await(Session session, CompletionStage<T> work, Consumer<T> then, Runnable failed) {
        async.onMain(work, (value, error) -> {
            if (!live(session)) return;
            if (error != null) {
                Log.err("A private messages request of " + session.data.uuid + " failed", error);
                failed.run();
                return;
            }
            then.accept(value);
        });
    }

    /** The players here a message can be written to. */
    List<Session> here(Session viewer) {
        return sessions.streamCached()
                .filter(s -> s != null && s != viewer && s.player != null && s.data != null)
                .toList();
    }

    private boolean live(Session session) {
        return sessions.get(session.data.uuid) == session;
    }
}
