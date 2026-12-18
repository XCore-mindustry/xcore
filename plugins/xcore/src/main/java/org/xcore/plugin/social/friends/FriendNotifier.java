package org.xcore.plugin.social.friends;

import io.avaje.inject.PostConstruct;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.service.ServerRegistryService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.protocol.generated.messages.identity.IdentityMessages.PlayerFriendInviteV1;
import org.xcore.protocol.generated.messages.identity.IdentityMessages.PlayerFriendshipChangedV1;
import org.xcore.protocol.generated.messages.identity.IdentityMessages.PlayerPresenceChangedV1;
import org.xcore.protocol.generated.messages.identity.PlayerFriendshipChangedV1Change;
import org.xcore.protocol.generated.messages.identity.PlayerPresenceChangedV1State;

import java.util.List;
import java.util.Objects;

import static com.ospx.flubundle.Bundle.args;

/**
 * Tells players on this server about their friends, one chat line each, never a window: a friend
 * came online, left this server for another, sent a request, accepted one, or invites them.
 * Every server gets every event and answers only for the players it hosts, as private messages do.
 * Each player chooses how much of this they get ({@link Notices}).
 */
@Singleton
@RequiredArgsConstructor
public class FriendNotifier {

    private final NetworkService network;
    private final FriendService friends;
    private final SessionService sessions;
    private final ServerRegistryService registry;
    private final TomlXcoreConfig config;
    private final Async async;

    @PostConstruct
    public void init() {
        registerListeners();
        network.registerReconnectHook(this::registerListeners);
    }

    void registerListeners() {
        network.subscribe(PlayerPresenceChangedV1.class, this::onPresence);
        network.subscribe(PlayerFriendshipChangedV1.class, event -> async.main(() -> onFriendship(event)));
        network.subscribe(PlayerFriendInviteV1.class, event -> async.main(() -> onInvite(event)));
    }

    /** Runs on a subscriber thread: the friends are read from storage before the game thread is asked. */
    void onPresence(PlayerPresenceChangedV1 event) {
        boolean arrivedHere = here(event.server());
        boolean leftHere = event.state() == PlayerPresenceChangedV1State.MOVED && here(event.previousServer());
        if (arrivedHere) async.main(() -> greet(event.playerUuid()));
        // A friend moving between two other servers is no news.
        if (event.state() == PlayerPresenceChangedV1State.MOVED && !leftHere) return;
        if (leftHere && !event.showServer()) return;

        friends.friendsOf(event.playerUuid()).thenAccept(uuids -> async.main(() -> tellFriends(event, uuids, leftHere)));
    }

    void tellFriends(PlayerPresenceChangedV1 event, List<String> uuids, boolean leftHere) {
        String server = serverName(event.server());
        for (String uuid : uuids) {
            Session session = sessions.getActive(uuid);
            if (session == null || session.player == null || !notices(session).presence()) continue;
            var arguments = args("name", event.playerName(), "pid", event.playerPid(), "server", server);
            if (leftHere) {
                session.locale().send("friend-notice-moved", arguments);
            } else if (!event.showServer()) {
                session.locale().send("friend-notice-online", arguments);
            } else if (here(event.server())) {
                session.locale().send("friend-notice-online-here", arguments);
            } else {
                session.locale().send("friend-notice-online-on", arguments);
            }
        }
    }

    /** A player who just arrived hears about requests waiting for them. */
    void greet(String uuid) {
        Session session = sessions.getActive(uuid);
        if (session == null || session.player == null || !notices(session).requests()) return;
        friends.pendingFor(session.data).thenAccept(count -> async.main(() -> {
            Session still = sessions.getActive(uuid);
            if (count > 0 && still != null && still.player != null) {
                still.locale().send("friend-notice-pending", args("count", count));
            }
        }));
    }

    void onFriendship(PlayerFriendshipChangedV1 event) {
        Session target = sessions.getActive(event.targetUuid());
        if (target == null || target.player == null || !notices(target).requests()) return;
        var arguments = args("name", event.actorName(), "pid", event.actorPid());
        if (event.change() == PlayerFriendshipChangedV1Change.REQUESTED) {
            target.locale().send("friend-notice-request", arguments);
        } else if (event.change() == PlayerFriendshipChangedV1Change.ACCEPTED) {
            target.locale().send("friend-notice-accepted", arguments);
        }
    }

    void onInvite(PlayerFriendInviteV1 event) {
        Session target = sessions.getActive(event.toUuid());
        if (target == null || target.player == null || !notices(target).requests()) return;
        if (target.data.blockedPrivateUuids != null && target.data.blockedPrivateUuids.contains(event.fromUuid())) return;
        target.locale().send("friend-notice-invite", args("name", event.fromName(), "pid", event.fromPid(),
                "server", serverName(event.server())));
    }

    private boolean here(String server) {
        return server != null && ServerRegistryService.normalizeId(server).equals(ServerRegistryService.normalizeId(config.server.name));
    }

    private String serverName(String server) {
        return registry.findServer(server).map(status -> status.template().name()).orElse(Objects.toString(server, "?"));
    }

    private static Notices notices(Session session) {
        return Notices.parse(session.data.friendNotices);
    }
}
