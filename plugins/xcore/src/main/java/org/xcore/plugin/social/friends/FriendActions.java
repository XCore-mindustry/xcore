package org.xcore.plugin.social.friends;

import com.mongodb.client.model.Updates;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.gen.Player;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.service.FindService;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.service.SecurityService;
import org.xcore.plugin.service.ServerTransferService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.social.presence.Presence;
import org.xcore.plugin.social.presence.PresenceService;
import org.xcore.plugin.social.presence.Visibility;
import org.xcore.protocol.generated.messages.identity.IdentityMessages.PlayerFriendInviteV1;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;

import static com.ospx.flubundle.Bundle.args;

/**
 * What a player can do with friends, for the commands and the friends menu alike: everything
 * that needs a {@link Session}, a server or presence on top of {@link FriendService}'s rules.
 * Answers are {@link Outcome}s; the caller shows them in chat or in a menu.
 */
@Singleton
@RequiredArgsConstructor
public class FriendActions {

    /** How long a player waits before inviting the same friend again. */
    static final long INVITE_COOLDOWN_MILLIS = 60_000L;

    private final FriendService friends;
    private final PresenceService presence;
    private final ServerTransferService transfers;
    private final FindService find;
    private final PlayerDataRepository players;
    private final NetworkService network;
    private final SecurityService security;
    private final Clock clock;
    private final Map<String, Long> lastInvites = new ConcurrentHashMap<>();

    /** A message for the actor: a bundle key and its arguments. */
    public record Outcome(boolean ok, String key, Map<String, Object> args) {
        static Outcome ok(String key, Map<String, Object> args) {
            return new Outcome(true, key, args);
        }

        static Outcome refused(String key, Map<String, Object> args) {
            return new Outcome(false, key, args);
        }

        static Outcome of(FriendResult result) {
            return new Outcome(result.changed(), result.key(), result.args());
        }
    }

    /**
     * The player a command names: an online player by name, or {@code #pid}, {@code @username}
     * or a uuid. Must be called on the game thread.
     */
    public CompletionStage<PlayerData> resolve(String query) {
        if (query == null || query.isBlank()) return CompletableFuture.completedFuture(null);
        Player online = find.playerByName(query.trim());
        if (online != null) {
            // An online player's data is in the session cache: no storage read here.
            PlayerData data = find.playerData(online.uuid());
            if (data != null) return CompletableFuture.completedFuture(data);
        }
        return find.resolvePlayerDataAsync(query.trim());
    }

    /** A request names the sender to the other player, so a muted player cannot send one. */
    public CompletionStage<Outcome> request(Session actor, PlayerData target) {
        var mute = security.checkMute(actor.player);
        if (mute.muted()) {
            return CompletableFuture.completedFuture(mute.muteData() == null
                    ? Outcome.refused("error-processing-request", args())
                    : Outcome.refused("you-are-muted", SecurityService.muteMessageArgs(
                            mute.muteData().adminName, mute.muteData().reason, mute.remaining())));
        }
        return friends.request(actor.data, actor.player.coloredName(), target).thenApply(Outcome::of);
    }

    public CompletionStage<Outcome> accept(Session actor, PlayerData other) {
        return friends.accept(actor.data, actor.player.coloredName(), other).thenApply(Outcome::of);
    }

    public CompletionStage<Outcome> decline(Session actor, PlayerData other) {
        return friends.decline(actor.data, other).thenApply(Outcome::of);
    }

    public CompletionStage<Outcome> cancel(Session actor, PlayerData other) {
        return friends.cancel(actor.data, other).thenApply(Outcome::of);
    }

    public CompletionStage<Outcome> remove(Session actor, PlayerData other) {
        return friends.remove(actor.data, actor.player.coloredName(), other).thenApply(Outcome::of);
    }

    /**
     * Where a friend plays, if they let friends see it. Refusals name why: not friends, offline,
     * or online without showing where.
     */
    public CompletionStage<Located> locate(Session actor, PlayerData friend) {
        if (friend == null) return CompletableFuture.completedFuture(Located.refused(null, "error-player-not-found", args()));
        return friends.areFriends(actor.data.uuid, friend.uuid).thenCompose(areFriends -> {
            if (!areFriends) {
                return CompletableFuture.completedFuture(Located.refused(friend, "friend-not-friends", named(friend)));
            }
            return presence.find(List.of(friend.uuid)).thenApply(found -> {
                Presence where = found.get(friend.uuid);
                if (where == null) return Located.refused(friend, "friend-offline", named(friend));
                if (!where.showsServer()) return Located.refused(friend, "friend-server-hidden", named(friend));
                return new Located(friend, where, null);
            });
        });
    }

    /** Where a friend is, or why the actor may not know. */
    public record Located(PlayerData friend, Presence presence, Outcome refusal) {
        static Located refused(PlayerData friend, String key, Map<String, Object> args) {
            return new Located(friend, null, Outcome.refused(key, args));
        }
    }

    /** Moves the actor to the server {@link #locate} found the friend on. Must be called on the game thread. */
    public Outcome join(Session actor, Located located) {
        if (located.refusal() != null) return located.refusal();
        var check = transfers.transfer(actor, located.presence().server());
        if (!check.allowed()) return Outcome.refused(check.refusalKey(), check.refusalArgs());
        return Outcome.ok("friend-joining", named(located.friend()));
    }

    /** Asks a friend to come to the actor's server. They are told on theirs. */
    public CompletionStage<Outcome> invite(Session actor, PlayerData friend) {
        return locateAnywhere(actor, friend).thenApply(refusal -> {
            if (refusal != null) return refusal;
            String key = actor.data.uuid + ">" + friend.uuid;
            long now = clock.millis();
            Long last = lastInvites.get(key);
            if (last != null && now - last < INVITE_COOLDOWN_MILLIS) {
                return Outcome.refused("friend-invite-cooldown",
                        args("seconds", Math.ceilDiv(INVITE_COOLDOWN_MILLIS - (now - last), 1000L)));
            }
            lastInvites.put(key, now);
            network.post(new PlayerFriendInviteV1(actor.data.uuid, actor.data.pid, actor.player.coloredName(),
                    friend.uuid, presence.server()));
            return Outcome.ok("friend-invite-sent", named(friend));
        });
    }

    /** A friend may be invited while online anywhere but here, whatever they show. */
    private CompletionStage<Outcome> locateAnywhere(Session actor, PlayerData friend) {
        return friends.areFriends(actor.data.uuid, friend.uuid).thenCompose(areFriends -> {
            if (!areFriends) return CompletableFuture.completedFuture(Outcome.refused("friend-not-friends", named(friend)));
            return presence.find(List.of(friend.uuid)).thenApply(found -> {
                Presence where = found.get(friend.uuid);
                if (where == null) return Outcome.refused("friend-offline", named(friend));
                if (Objects.equals(where.server(), presence.server())) return Outcome.refused("friend-invite-here", named(friend));
                return null;
            });
        });
    }

    /** Changes what friends see of the actor, at once on every server. */
    public Outcome setVisibility(Session actor, Visibility visibility) {
        actor.data.friendVisibility = visibility.id();
        players.updateByUuidAsync(actor.data.uuid, Updates.set("friend_visibility", visibility.id()));
        presence.visibilityChanged(actor);
        return Outcome.ok("friend-settings-saved", args());
    }

    public Outcome setRequests(Session actor, boolean open) {
        actor.data.friendRequests = open;
        players.updateByUuidAsync(actor.data.uuid, Updates.set("friend_requests", open));
        return Outcome.ok("friend-settings-saved", args());
    }

    public Outcome setNotices(Session actor, Notices notices) {
        actor.data.friendNotices = notices.id();
        players.updateByUuidAsync(actor.data.uuid, Updates.set("friend_notices", notices.id()));
        return Outcome.ok("friend-settings-saved", args());
    }

    static Map<String, Object> named(PlayerData player) {
        return args("target", player.nickname, "pid", player.pid);
    }
}
