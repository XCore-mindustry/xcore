package org.xcore.plugin.ui.menu.friends;

import arc.util.Log;
import mindustry.ui.builder.MenuResult;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.social.friends.FriendActions;
import org.xcore.plugin.social.friends.FriendActions.Outcome;
import org.xcore.plugin.social.friends.Notices;
import org.xcore.plugin.social.presence.Visibility;
import org.xcore.plugin.ui.menu.friends.FriendsModel.Settings;
import org.xcore.plugin.ui.menu.friends.FriendsModel.Tab;
import org.xcore.ui.VNode;
import org.xcore.ui.kit.Screen;
import org.xcore.ui.runtime.ActionRouter;
import org.xcore.ui.runtime.ControllerContext;
import org.xcore.ui.runtime.Dispatcher;
import org.xcore.ui.runtime.UiController;
import org.xcore.ui.runtime.UpdateResult;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.BiFunction;

import static com.ospx.flubundle.Bundle.args;
import static org.xcore.plugin.ui.kit.Texts.t;

/**
 * The {@code /friends} dialog: friends and where they play, requests to answer, and what the
 * viewer shows of themselves. Everything that changes friendships goes through
 * {@link FriendActions}, as the commands do; {@link FriendsView} lays it out.
 */
public class FriendsUiController implements UiController<FriendsModel, FriendsUiController.FriendsEvent> {

    /** The key of every storage round trip: a newer one supersedes the one before. */
    private static final String LOAD = "load";

    private final FriendsMenu menu;
    private final FriendActions actions;
    private final FriendsView view;
    private final Async async;
    private final Session session;

    public FriendsUiController(FriendsMenu menu, FriendActions actions, FriendsView view, Async async, Session session) {
        this.menu = menu;
        this.actions = actions;
        this.view = view;
        this.async = async;
        this.session = session;
    }

    /** Players are named by PID: what a button carries is sent to the client, and a UUID must not be. */
    public sealed interface FriendsEvent {
        record SelectTab(Tab tab) implements FriendsEvent {}
        record SelectPage(int page) implements FriendsEvent {}
        record Select(int pid) implements FriendsEvent {}
        record Join(int pid) implements FriendsEvent {}
        record Invite(int pid) implements FriendsEvent {}
        /** Sends a request to a player on this server. */
        record Add(int pid) implements FriendsEvent {}
        /** Pressed once it asks for confirmation; pressed again it removes the friend. */
        record Remove(int pid) implements FriendsEvent {}
        record Accept(int pid) implements FriendsEvent {}
        record Decline(int pid) implements FriendsEvent {}
        record Cancel(int pid) implements FriendsEvent {}
        record SetVisibility(Visibility visibility) implements FriendsEvent {}
        record SetRequests(boolean open) implements FriendsEvent {}
        record SetNotices(Notices notices) implements FriendsEvent {}
        record Refresh() implements FriendsEvent {}
        /** Storage answered: the dialog as it is now. */
        record Loaded(FriendsModel model) implements FriendsEvent {}
        /** An action that changed nothing stored answered. */
        record Answered(Outcome outcome) implements FriendsEvent {}
        record Close() implements FriendsEvent {}
    }

    @Override
    public UpdateResult<FriendsModel> update(FriendsModel model, FriendsEvent event, ControllerContext context) {
        return switch (event) {
            case FriendsEvent.SelectTab(Tab tab) -> UpdateResult.rerender(model.withTab(tab));
            case FriendsEvent.SelectPage(int page) -> UpdateResult.rerender(model.withPage(page));
            case FriendsEvent.Select(int pid) -> UpdateResult.rerender(model.withSelected(pid));
            case FriendsEvent.Join(int pid) -> join(model, pid);
            case FriendsEvent.Invite(int pid) -> answer(model, pid, actions::invite);
            case FriendsEvent.Add(int pid) -> change(model, pid, actions::request);
            case FriendsEvent.Remove(int pid) -> Objects.equals(pid, model.confirmRemove())
                    ? change(model, pid, actions::remove)
                    : UpdateResult.rerender(model.withConfirmRemove(pid));
            case FriendsEvent.Accept(int pid) -> change(model, pid, actions::accept);
            case FriendsEvent.Decline(int pid) -> change(model, pid, actions::decline);
            case FriendsEvent.Cancel(int pid) -> change(model, pid, actions::cancel);
            case FriendsEvent.SetVisibility(Visibility visibility) -> saved(model, actions.setVisibility(session, visibility));
            case FriendsEvent.SetRequests(boolean open) -> saved(model, actions.setRequests(session, open));
            case FriendsEvent.SetNotices(Notices notices) -> saved(model, actions.setNotices(session, notices));
            case FriendsEvent.Refresh() -> reload(model, CompletableFuture.completedFuture(null));
            case FriendsEvent.Loaded(FriendsModel loaded) -> UpdateResult.rerender(loaded);
            case FriendsEvent.Answered(Outcome outcome) ->
                    UpdateResult.rerender(model.withFeedback(t(session, outcome.key(), outcome.args()), outcome.ok()));
            case FriendsEvent.Close() -> UpdateResult.close(model);
        };
    }

    /** An action that changes friendships: the lists are read again once it is done. */
    private UpdateResult<FriendsModel> change(FriendsModel model, int pid,
                                              BiFunction<Session, PlayerData, CompletionStage<Outcome>> action) {
        Optional<PlayerData> other = model.player(pid);
        if (other.isEmpty()) return UpdateResult.of(model);
        return reload(model, action.apply(session, other.get()));
    }

    private UpdateResult<FriendsModel> reload(FriendsModel model, CompletionStage<Outcome> action) {
        return UpdateResult.of(model).effect(LOAD, (Dispatcher<FriendsEvent> dialog) ->
                menu.reload(session, model, action, loaded -> dialog.dispatch(new FriendsEvent.Loaded(loaded))));
    }

    /** An action that changes nothing stored: only its answer is shown. */
    private UpdateResult<FriendsModel> answer(FriendsModel model, int pid,
                                              BiFunction<Session, PlayerData, CompletionStage<Outcome>> action) {
        Optional<PlayerData> other = model.player(pid);
        if (other.isEmpty()) return UpdateResult.of(model);
        return UpdateResult.of(model).effect(LOAD, (Dispatcher<FriendsEvent> dialog) ->
                action.apply(session, other.get()).whenComplete((outcome, error) -> answered(dialog, outcome, error)));
    }

    private UpdateResult<FriendsModel> join(FriendsModel model, int pid) {
        Optional<PlayerData> friend = model.player(pid);
        if (friend.isEmpty()) return UpdateResult.of(model);
        return UpdateResult.of(model).effect(LOAD, (Dispatcher<FriendsEvent> dialog) ->
                actions.locate(session, friend.get()).whenComplete((located, error) -> {
                    if (error != null) {
                        answered(dialog, null, error);
                        return;
                    }
                    // The move itself happens on the game thread.
                    menuThread(() -> dialog.dispatch(new FriendsEvent.Answered(actions.join(session, located))));
                }));
    }

    private void answered(Dispatcher<FriendsEvent> dialog, Outcome outcome, Throwable error) {
        if (error != null) Log.err("A friends action of " + session.data.uuid + " failed", error);
        Outcome shown = error != null ? new Outcome(false, "error-processing-request", args()) : outcome;
        menuThread(() -> dialog.dispatch(new FriendsEvent.Answered(shown)));
    }

    private void menuThread(Runnable task) {
        async.main(() -> {
            if (Async.isPlayerOnline(session.player) && session.data != null) task.run();
        });
    }

    private UpdateResult<FriendsModel> saved(FriendsModel model, Outcome outcome) {
        return UpdateResult.rerender(model.withSettings(Settings.of(session.data), t(session, outcome.key(), outcome.args())));
    }

    private static final ActionRouter<FriendsEvent> ACTIONS = ActionRouter.<FriendsEvent>create()
            .on("action:close", FriendsEvent.Close::new)
            .on("action:refresh", FriendsEvent.Refresh::new)
            .on("action:requests:on", () -> new FriendsEvent.SetRequests(true))
            .on("action:requests:off", () -> new FriendsEvent.SetRequests(false))
            .prefix("action:tab:", name -> constant(Tab.class, name) instanceof Tab tab ? new FriendsEvent.SelectTab(tab) : null)
            .prefix("action:visibility:", id -> new FriendsEvent.SetVisibility(Visibility.parse(id)))
            .prefix("action:notices:", id -> new FriendsEvent.SetNotices(Notices.parse(id)))
            .prefixInt("action:page:", FriendsEvent.SelectPage::new)
            .prefixInt("action:select:", FriendsEvent.Select::new)
            .prefixInt("action:join:", FriendsEvent.Join::new)
            .prefixInt("action:invite:", FriendsEvent.Invite::new)
            .prefixInt("action:add:", FriendsEvent.Add::new)
            .prefixInt("action:remove:", FriendsEvent.Remove::new)
            .prefixInt("action:accept:", FriendsEvent.Accept::new)
            .prefixInt("action:decline:", FriendsEvent.Decline::new)
            .prefixInt("action:cancel:", FriendsEvent.Cancel::new);

    @Override
    public FriendsEvent parseEvent(MenuResult result) {
        return ACTIONS.parse(result);
    }

    private static <T extends Enum<T>> T constant(Class<T> type, String name) {
        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    @Override
    public VNode render(FriendsModel model) {
        return Screen.compact(screen -> view.window(model, screen, session));
    }
}
