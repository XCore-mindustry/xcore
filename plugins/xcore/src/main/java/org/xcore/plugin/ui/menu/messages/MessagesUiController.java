package org.xcore.plugin.ui.menu.messages;

import lombok.RequiredArgsConstructor;
import mindustry.ui.builder.MenuResult;
import org.bson.types.ObjectId;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.PrivateMessage;
import org.xcore.plugin.service.PrivateMessageService;
import org.xcore.plugin.service.PrivateMessageService.InboxPage;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.ui.menu.messages.MessagesModel.View;
import org.xcore.ui.VNode;
import org.xcore.ui.kit.Screen;
import org.xcore.ui.runtime.ActionRouter;
import org.xcore.ui.runtime.ControllerContext;
import org.xcore.ui.runtime.Dispatcher;
import org.xcore.ui.runtime.UiController;
import org.xcore.ui.runtime.UpdateResult;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

import static org.xcore.plugin.ui.kit.Texts.t;

/**
 * The private messages dialog: the inbox, a message with its answer, a new message and the
 * blocked players. What the service refuses it explains in the chat, so the dialog only says
 * that it was refused.
 */
@RequiredArgsConstructor
final class MessagesUiController implements UiController<MessagesModel, MessagesUiController.MessagesEvent> {

    /** The key of every storage round trip but a sent message: a newer one supersedes the one before. */
    private static final String LOAD = "load";

    private final MessageMenu menu;
    private final PrivateMessageService messages;
    private final MessagesView view;
    private final Session session;

    sealed interface MessagesEvent {
        record OpenInbox(int page) implements MessagesEvent {}
        record OpenBlocked() implements MessagesEvent {}
        record BlockedPage(int page) implements MessagesEvent {}
        record Read(ObjectId id) implements MessagesEvent {}
        record Reply(String text) implements MessagesEvent {}
        /** Pressed once it asks for confirmation; pressed again it deletes the message. */
        record Delete(String text) implements MessagesEvent {}
        record ToggleBlock(String text) implements MessagesEvent {}
        record Unblock(int pid) implements MessagesEvent {}
        record Compose() implements MessagesEvent {}
        record Address(int pid, String text) implements MessagesEvent {}
        record Send(String to, String text) implements MessagesEvent {}
        /** Storage answered: what it changes in the dialog as it is by then. */
        record Answered(UnaryOperator<MessagesModel> change) implements MessagesEvent {}
    }

    @Override
    public UpdateResult<MessagesModel> update(MessagesModel model, MessagesEvent event, ControllerContext context) {
        return switch (event) {
            case MessagesEvent.OpenInbox(int page) -> inbox(model, page);
            case MessagesEvent.OpenBlocked() -> load(model, () -> messages.listBlocked(session),
                    players -> now -> now.open(View.BLOCKED).withBlocked(players).withBlockedPage(1));
            case MessagesEvent.BlockedPage(int page) -> UpdateResult.rerender(model.withBlockedPage(page).answer(null, false));
            case MessagesEvent.Read(ObjectId id) -> read(model, id);
            case MessagesEvent.Reply(String text) -> model.opened() == null ? UpdateResult.of(model)
                    : send(model.withText(text), () -> messages.send(session, model.opened().fromPid, text));
            case MessagesEvent.Delete(String text) -> delete(model, text);
            case MessagesEvent.ToggleBlock(String text) -> toggleBlock(model, text);
            case MessagesEvent.Unblock(int pid) -> load(model, () -> messages.unblock(session, pid)
                            .thenCompose(ignored -> messages.listBlocked(session)),
                    players -> now -> now.withBlocked(players).withBlockedPage(Math.min(now.blockedPage(), view.pages(players))));
            case MessagesEvent.Compose() -> UpdateResult.rerender(model.open(View.COMPOSE)
                    .withTo(session.lastPrivateTargetPid == null ? "" : "#" + session.lastPrivateTargetPid))
                    // What was still loading must not take the place of the new message.
                    .effect(LOAD, dialog -> { });
            case MessagesEvent.Address(int pid, String text) ->
                    UpdateResult.rerender(model.withTo("#" + pid).withText(text).answer(null, false));
            case MessagesEvent.Send(String to, String text) -> send(model.withTo(to).withText(text));
            case MessagesEvent.Answered(UnaryOperator<MessagesModel> change) -> UpdateResult.rerender(change.apply(model));
        };
    }

    private UpdateResult<MessagesModel> inbox(MessagesModel model, int page) {
        return load(model, () -> messages.inbox(session.data.uuid, page),
                inbox -> now -> now.withInbox(inbox).open(View.INBOX));
    }

    /** A message and, when opening it marked it read, the inbox as it is since. */
    private record Opened(PrivateMessage message, InboxPage inbox) {}

    /** Opens a message, which marks it read. */
    private UpdateResult<MessagesModel> read(MessagesModel model, ObjectId id) {
        String uuid = session.data.uuid;
        return load(model, () -> messages.getMessage(id, uuid).thenCompose(message ->
                        message == null || message.readAt > 0
                                ? CompletableFuture.completedFuture(new Opened(message, model.inbox()))
                                : messages.markRead(message, uuid).thenCompose(read ->
                                messages.inbox(uuid, model.inbox().page()).thenApply(inbox -> new Opened(read, inbox)))),
                opened -> now -> opened.message() == null
                        ? now.answer(t(session, "error-private-message-not-found"), false)
                        : now.withInbox(opened.inbox()).withOpened(opened.message()).open(View.MESSAGE));
    }

    private UpdateResult<MessagesModel> delete(MessagesModel model, String text) {
        PrivateMessage message = model.opened();
        if (message == null) return UpdateResult.of(model);
        if (!model.confirmDelete()) {
            return UpdateResult.rerender(model.withText(text).answer(null, false).withConfirmDelete(true));
        }
        String uuid = session.data.uuid;
        return load(model, () -> messages.softDelete(message.id, uuid)
                        .thenCompose(deleted -> deleted ? messages.inbox(uuid, model.inbox().page())
                                : CompletableFuture.<InboxPage>completedFuture(null)),
                inbox -> now -> inbox == null ? failed(now)
                        : now.withInbox(inbox).open(View.INBOX).answer(t(session, "private-message-deleted"), true));
    }

    private UpdateResult<MessagesModel> toggleBlock(MessagesModel model, String text) {
        PrivateMessage message = model.opened();
        if (message == null) return UpdateResult.of(model);
        return load(model.withText(text), () -> MessagesView.isBlocked(session.data, message)
                        ? messages.unblock(session, message.fromPid) : messages.block(session, message.fromPid),
                changed -> now -> changed ? now.answer(null, false) : refused(now));
    }

    private UpdateResult<MessagesModel> send(MessagesModel model) {
        Integer pid = messages.parseMenuPid(model.to());
        return send(model, () -> pid != null ? messages.send(session, pid, model.text())
                : messages.sendByTarget(session, model.to().trim(), model.text()));
    }

    /** One message at a time, and what came of it is said wherever the player is in the dialog by then. */
    private UpdateResult<MessagesModel> send(MessagesModel model, Supplier<? extends CompletionStage<Boolean>> work) {
        if (model.sending()) return UpdateResult.of(model);
        return UpdateResult.of(model.withSending(true)).effect((Dispatcher<MessagesEvent> dialog) ->
                await(dialog, work, sent -> now -> sent(now.withSending(false), sent), now -> failed(now.withSending(false))));
    }

    /** A message that went out leaves the field empty for the next; one that did not keeps what was typed. */
    private MessagesModel sent(MessagesModel model, boolean sent) {
        return sent ? model.withText("").answer(t(session, "private-message-sent-short"), true) : refused(model);
    }

    private MessagesModel refused(MessagesModel model) {
        return model.answer(t(session, "private-message-refused"), false);
    }

    private MessagesModel failed(MessagesModel model) {
        return model.answer(t(session, "error-processing-request"), false);
    }

    private <T> UpdateResult<MessagesModel> load(MessagesModel model, Supplier<? extends CompletionStage<T>> work,
                                                 Function<T, UnaryOperator<MessagesModel>> then) {
        return UpdateResult.of(model).effect(LOAD, (Dispatcher<MessagesEvent> dialog) -> await(dialog, work, then, this::failed));
    }

    private <T> void await(Dispatcher<MessagesEvent> dialog, Supplier<? extends CompletionStage<T>> work,
                           Function<T, UnaryOperator<MessagesModel>> then, UnaryOperator<MessagesModel> failed) {
        menu.await(session, work.get(), value -> dialog.dispatch(new MessagesEvent.Answered(then.apply(value))),
                () -> dialog.dispatch(new MessagesEvent.Answered(failed)));
    }

    private static final ActionRouter<MessagesEvent> ACTIONS = ActionRouter.<MessagesEvent>create()
            .on("action:blocked", MessagesEvent.OpenBlocked::new)
            .on("action:compose", MessagesEvent.Compose::new)
            .onResult("action:reply", result -> new MessagesEvent.Reply(text(result)))
            .onResult("action:delete", result -> new MessagesEvent.Delete(text(result)))
            .onResult("action:block", result -> new MessagesEvent.ToggleBlock(text(result)))
            .onResult("action:send", result -> new MessagesEvent.Send(
                    result.getString(MessagesView.FIELD_TO, ""), text(result)))
            .prefixInt("action:inbox:", MessagesEvent.OpenInbox::new)
            .prefixInt("action:blocked:", MessagesEvent.BlockedPage::new)
            .prefixInt("action:unblock:", MessagesEvent.Unblock::new)
            .prefix("action:read:", id -> ObjectId.isValid(id) ? new MessagesEvent.Read(new ObjectId(id)) : null)
            .prefixResult("action:to:", (pid, result) -> pid.matches("\\d{1,9}")
                    ? new MessagesEvent.Address(Integer.parseInt(pid), text(result)) : null);

    private static String text(MenuResult result) {
        return result.getString(MessagesView.FIELD_TEXT, "");
    }

    @Override
    public MessagesEvent parseEvent(MenuResult result) {
        return ACTIONS.parse(result);
    }

    @Override
    public VNode render(MessagesModel model) {
        List<PlayerData> here = model.view() == View.COMPOSE
                ? menu.here(session).stream().map(other -> other.data).toList() : List.of();
        return Screen.compact(screen -> view.window(model, here, screen));
    }
}
