package org.xcore.plugin.ui.menu.friends;

import arc.util.Log;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.service.ServerRegistryService;
import org.xcore.plugin.service.ServerTransferService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.social.friends.FriendActions;
import org.xcore.plugin.social.friends.FriendActions.Outcome;
import org.xcore.plugin.social.friends.FriendList;
import org.xcore.plugin.social.friends.FriendService;
import org.xcore.plugin.social.presence.Presence;
import org.xcore.plugin.social.presence.PresenceService;
import org.xcore.plugin.ui.MenuService;
import org.xcore.plugin.ui.menu.friends.FriendsModel.Request;
import org.xcore.plugin.ui.menu.friends.FriendsModel.Settings;
import org.xcore.plugin.ui.menu.friends.FriendsModel.Tab;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionStage;
import java.util.function.Consumer;

import static org.xcore.plugin.ui.kit.Texts.t;

/**
 * Entry point of the {@code /friends} dialog. Reads the viewer's friends, their requests and
 * where the friends are, and turns them into a {@link FriendsModel} on the game thread, where the
 * server registry is read.
 */
@Singleton
@RequiredArgsConstructor
public class FriendsMenu {

    private final FriendService friends;
    private final FriendActions actions;
    private final PresenceService presence;
    private final ServerRegistryService registry;
    private final ServerTransferService transfers;
    private final MenuService menuService;
    private final Async async;
    private final Clock clock;

    /** What storage and presence say, before the game thread lays it out. */
    record Snapshot(FriendList list, Map<String, Presence> presence) {}

    public void open(Session session) {
        if (session == null || session.player == null || session.data == null) return;
        session.clear();

        var controller = new FriendsUiController(this, actions, new FriendsView(clock), async, session);
        long requested = session.nextUiVersion();
        async.onMain(load(session.data), (snapshot, error) -> {
            if (session.uiVersion() != requested || !Async.isPlayerOnline(session.player) || session.data == null) {
                return; // The player opened something else, or left, while this was loading.
            }
            if (error != null) {
                Log.err("Failed to load the friends of " + session.data.uuid, error);
                session.locale().send("error-processing-request");
                return;
            }
            menuService.openUi(session, controller, model(session, snapshot, Tab.FRIENDS, null), true);
        });
    }

    /**
     * Waits for {@code action}, then reads everything again so the dialog shows what the action
     * changed, with the action's answer on top. {@code shown} gets the new model on the game
     * thread.
     */
    void reload(Session session, FriendsModel current, CompletionStage<Outcome> action, Consumer<FriendsModel> shown) {
        PlayerData viewer = session.data;
        CompletionStage<Reloaded> stage = action.thenCompose(outcome ->
                load(viewer).thenApply(snapshot -> new Reloaded(outcome, snapshot)));
        async.onMain(stage, (reloaded, error) -> {
            if (!Async.isPlayerOnline(session.player) || session.data == null) return;
            if (error != null) {
                Log.err("Failed to reload the friends of " + viewer.uuid, error);
                shown.accept(current.withFeedback(t(session, "error-processing-request"), false));
                return;
            }
            FriendsModel model = model(session, reloaded.snapshot(), current.tab(), current.selected());
            Outcome outcome = reloaded.outcome();
            shown.accept(outcome == null ? model
                    : model.withFeedback(t(session, outcome.key(), outcome.args()), outcome.ok()));
        });
    }

    private record Reloaded(Outcome outcome, Snapshot snapshot) {}

    CompletionStage<Snapshot> load(PlayerData viewer) {
        return friends.list(viewer).thenCompose(list ->
                presence.find(list.friendUuids()).thenApply(found -> new Snapshot(list, found)));
    }

    /** Must be called on the game thread. */
    FriendsModel model(Session viewer, Snapshot snapshot, Tab tab, String selected) {
        String here = presence.server();
        boolean admin = viewer.player != null && viewer.player.admin;
        List<FriendRow> rows = snapshot.list().friends().stream()
                .map(entry -> FriendRow.of(entry.player(), snapshot.presence().get(entry.uuid()), here,
                        registry::findServer, server -> transfers.check(server, admin)))
                .sorted(FriendRow.ORDER)
                .toList();
        boolean stillThere = selected != null && rows.stream().anyMatch(row -> row.uuid().equals(selected));
        return new FriendsModel(tab, rows, requests(snapshot.list().incoming()), requests(snapshot.list().outgoing()),
                Settings.of(viewer.data), stillThere ? selected : null, null, null, false);
    }

    private static List<Request> requests(List<FriendList.Entry> entries) {
        return entries.stream()
                .map(entry -> new Request(entry.player(), entry.friendship().createdAt()))
                .sorted((a, b) -> Long.compare(b.sentAt(), a.sentAt()))
                .toList();
    }
}
