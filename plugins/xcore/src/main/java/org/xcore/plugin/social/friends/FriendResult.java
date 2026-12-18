package org.xcore.plugin.social.friends;

import org.xcore.plugin.model.PlayerData;

import java.util.Map;

import com.ospx.flubundle.Bundle;

/** What became of a friend action. {@link #key()} names the bundle message that tells the actor. */
public sealed interface FriendResult {

    /** The request was sent, or looks sent to a player who blocked the actor. */
    record Requested(PlayerData other) implements FriendResult {}
    /** The two are friends now. */
    record Accepted(PlayerData other) implements FriendResult {}
    record Declined(PlayerData other) implements FriendResult {}
    record Cancelled(PlayerData other) implements FriendResult {}
    record Removed(PlayerData other) implements FriendResult {}
    record AlreadyFriends(PlayerData other) implements FriendResult {}
    record AlreadyRequested(PlayerData other) implements FriendResult {}
    record NoRequest(PlayerData other) implements FriendResult {}
    record NotFriends(PlayerData other) implements FriendResult {}
    /** The actor blocked this player and has to unblock them first. */
    record YouBlocked(PlayerData other) implements FriendResult {}
    /** The player accepts no friend requests. */
    record RequestsClosed(PlayerData other) implements FriendResult {}
    /** The other player has as many friends as anyone may. */
    record TheirLimit(PlayerData other) implements FriendResult {}
    record FriendLimit(int limit) implements FriendResult {}
    record TooManyRequests(int limit) implements FriendResult {}
    record Self() implements FriendResult {}
    record NotFound() implements FriendResult {}
    /** Storage failed or is read-only. */
    record Unavailable() implements FriendResult {}

    default boolean changed() {
        return this instanceof Requested || this instanceof Accepted || this instanceof Declined
                || this instanceof Cancelled || this instanceof Removed;
    }

    default String key() {
        return switch (this) {
            case Requested ignored -> "friend-request-sent";
            case Accepted ignored -> "friend-accepted";
            case Declined ignored -> "friend-declined";
            case Cancelled ignored -> "friend-cancelled";
            case Removed ignored -> "friend-removed";
            case AlreadyFriends ignored -> "friend-already";
            case AlreadyRequested ignored -> "friend-already-requested";
            case NoRequest ignored -> "friend-no-request";
            case NotFriends ignored -> "friend-not-friends";
            case YouBlocked ignored -> "friend-you-blocked";
            case RequestsClosed ignored -> "friend-requests-closed";
            case TheirLimit ignored -> "friend-their-limit";
            case FriendLimit ignored -> "friend-limit";
            case TooManyRequests ignored -> "friend-too-many-requests";
            case Self ignored -> "friend-self";
            case NotFound ignored -> "error-player-not-found";
            case Unavailable ignored -> "error-processing-request";
        };
    }

    default Map<String, Object> args() {
        return switch (this) {
            case Requested r -> named(r.other());
            case Accepted r -> named(r.other());
            case Declined r -> named(r.other());
            case Cancelled r -> named(r.other());
            case Removed r -> named(r.other());
            case AlreadyFriends r -> named(r.other());
            case AlreadyRequested r -> named(r.other());
            case NoRequest r -> named(r.other());
            case NotFriends r -> named(r.other());
            case YouBlocked r -> named(r.other());
            case RequestsClosed r -> named(r.other());
            case TheirLimit r -> named(r.other());
            case FriendLimit r -> Bundle.args("limit", r.limit());
            case TooManyRequests r -> Bundle.args("limit", r.limit());
            case Self ignored -> Bundle.args();
            case NotFound ignored -> Bundle.args();
            case Unavailable ignored -> Bundle.args();
        };
    }

    private static Map<String, Object> named(PlayerData player) {
        return Bundle.args("target", player.nickname, "pid", player.pid);
    }
}
