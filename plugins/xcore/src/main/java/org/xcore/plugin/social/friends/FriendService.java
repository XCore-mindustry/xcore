package org.xcore.plugin.social.friends;

import arc.util.Log;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.xcore.plugin.concurrent.StorageExecutor;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.service.NetworkService;
import org.xcore.protocol.generated.messages.identity.IdentityMessages.PlayerFriendshipChangedV1;
import org.xcore.protocol.generated.messages.identity.PlayerFriendshipChangedV1Change;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.Supplier;

/**
 * The rules of friendship. Every action runs on the storage executor and answers with a
 * {@link FriendResult}; a change is announced with {@code player.friendship.changed} so the
 * server hosting the other player can tell them and refresh its friend lists.
 * <p>
 * Friendship is mutual: a request waits until the other player accepts it, and two players
 * who ask each other are friends at once. A block ends a friendship and its requests.
 */
@Singleton
@RequiredArgsConstructor
public class FriendService {

    public static final int MAX_FRIENDS = 100;
    public static final int MAX_OUTGOING = 20;
    public static final Duration REQUEST_TTL = Duration.ofDays(14);

    private final FriendStore store;
    private final PlayerDataRepository players;
    private final StorageExecutor storage;
    private final NetworkService network;
    private final TomlXcoreConfig config;
    private final Clock clock;

    /** Sends {@code actor}'s request to {@code target}, or accepts the target's own request. */
    public CompletionStage<FriendResult> request(PlayerData actor, String actorName, PlayerData target) {
        return run(actor, target, () -> {
            long now = clock.millis();
            FriendPair pair = FriendPair.of(actor.uuid, target.uuid);
            Optional<Friendship> existing = store.find(pair, now);
            if (existing.isPresent()) {
                Friendship friendship = existing.get();
                if (friendship.accepted()) return new FriendResult.AlreadyFriends(target);
                if (friendship.outgoingFor(actor.uuid)) return new FriendResult.AlreadyRequested(target);
            }
            // Before accepting: a blocked player's request waits unseen and must not turn into a friendship.
            if (blocked(actor, target)) return new FriendResult.YouBlocked(target);
            if (existing.isPresent()) return acceptNow(actor, actorName, target, pair, now);
            if (Boolean.FALSE.equals(target.friendRequests)) {
                return new FriendResult.RequestsClosed(target);
            }

            List<Friendship> mine = store.listFor(actor.uuid, now);
            if (count(mine, actor.uuid, Kind.FRIEND) >= MAX_FRIENDS) return new FriendResult.FriendLimit(MAX_FRIENDS);
            if (count(mine, actor.uuid, Kind.OUTGOING) >= MAX_OUTGOING) return new FriendResult.TooManyRequests(MAX_OUTGOING);
            if (count(store.listFor(target.uuid, now), target.uuid, Kind.FRIEND) >= MAX_FRIENDS) {
                return new FriendResult.TheirLimit(target);
            }

            if (!store.insert(Friendship.request(actor.uuid, target.uuid, now, now + REQUEST_TTL.toMillis()))) {
                // Someone wrote the pair in between: answer from what is there now.
                return store.find(pair, now).map(f -> f.accepted()
                                ? (FriendResult) new FriendResult.AlreadyFriends(target)
                                : new FriendResult.AlreadyRequested(target))
                        .orElseGet(FriendResult.Unavailable::new);
            }
            // A player who blocked the actor is not told; the request waits unseen.
            if (!blocked(target, actor)) announce(actor, actorName, target, PlayerFriendshipChangedV1Change.REQUESTED);
            return new FriendResult.Requested(target);
        });
    }

    /** Accepts {@code other}'s request. */
    public CompletionStage<FriendResult> accept(PlayerData actor, String actorName, PlayerData other) {
        return run(actor, other, () -> {
            long now = clock.millis();
            FriendPair pair = FriendPair.of(actor.uuid, other.uuid);
            Optional<Friendship> existing = store.find(pair, now);
            if (existing.isEmpty() || !existing.get().incomingFor(actor.uuid)) {
                return existing.filter(Friendship::accepted).isPresent()
                        ? new FriendResult.AlreadyFriends(other) : new FriendResult.NoRequest(other);
            }
            return acceptNow(actor, actorName, other, pair, now);
        });
    }

    /** Turns down {@code other}'s request. They are not told. */
    public CompletionStage<FriendResult> decline(PlayerData actor, PlayerData other) {
        return run(actor, other, () -> store.deleteRequest(FriendPair.of(actor.uuid, other.uuid), other.uuid)
                ? new FriendResult.Declined(other) : new FriendResult.NoRequest(other));
    }

    /** Takes back the actor's own request to {@code other}. */
    public CompletionStage<FriendResult> cancel(PlayerData actor, PlayerData other) {
        return run(actor, other, () -> store.deleteRequest(FriendPair.of(actor.uuid, other.uuid), actor.uuid)
                ? new FriendResult.Cancelled(other) : new FriendResult.NoRequest(other));
    }

    /** Ends a friendship. The other player is not told, but their friend list updates. */
    public CompletionStage<FriendResult> remove(PlayerData actor, String actorName, PlayerData other) {
        return run(actor, other, () -> {
            FriendPair pair = FriendPair.of(actor.uuid, other.uuid);
            Optional<Friendship> existing = store.find(pair, clock.millis());
            if (existing.isEmpty() || !existing.get().accepted() || !store.delete(pair)) {
                return new FriendResult.NotFriends(other);
            }
            announce(actor, actorName, other, PlayerFriendshipChangedV1Change.REMOVED);
            return new FriendResult.Removed(other);
        });
    }

    /** A block ends whatever the two had: friendship or requests either way. */
    public CompletionStage<Boolean> forget(PlayerData actor, String actorName, PlayerData blocked) {
        if (Objects.equals(actor.uuid, blocked.uuid)) return CompletableFuture.completedFuture(false);
        return storage.supply(() -> {
            boolean deleted = store.delete(FriendPair.of(actor.uuid, blocked.uuid));
            if (deleted) announce(actor, actorName, blocked, PlayerFriendshipChangedV1Change.REMOVED);
            return deleted;
        });
    }

    /** {@code viewer}'s friends and open requests, with each other player's stored data. */
    public CompletionStage<FriendList> list(PlayerData viewer) {
        return storage.supply(() -> {
            List<Friendship> friendships = store.listFor(viewer.uuid, clock.millis());
            if (friendships.isEmpty()) return FriendList.empty();
            Map<String, PlayerData> others = new HashMap<>();
            for (PlayerData data : players.findByUuids(friendships.stream().map(f -> f.other(viewer.uuid)).toList())) {
                others.put(data.uuid, data);
            }
            List<FriendList.Entry> friends = new ArrayList<>();
            List<FriendList.Entry> incoming = new ArrayList<>();
            List<FriendList.Entry> outgoing = new ArrayList<>();
            for (Friendship friendship : friendships) {
                PlayerData other = others.get(friendship.other(viewer.uuid));
                if (other == null) continue;
                var entry = new FriendList.Entry(friendship, other);
                if (friendship.accepted()) friends.add(entry);
                else if (friendship.outgoingFor(viewer.uuid)) outgoing.add(entry);
                else if (!blocked(viewer, other)) incoming.add(entry);
            }
            return new FriendList(List.copyOf(friends), List.copyOf(incoming), List.copyOf(outgoing));
        });
    }

    /** The uuids of {@code uuid}'s friends. */
    public CompletionStage<List<String>> friendsOf(String uuid) {
        return storage.supply(() -> store.listFor(uuid, clock.millis()).stream()
                .filter(Friendship::accepted)
                .map(f -> f.other(uuid))
                .toList());
    }

    /** How many requests {@code viewer} has not answered, leaving out blocked players'. */
    public CompletionStage<Integer> pendingFor(PlayerData viewer) {
        return storage.supply(() -> (int) store.listFor(viewer.uuid, clock.millis()).stream()
                .filter(f -> f.incomingFor(viewer.uuid))
                .filter(f -> viewer.blockedPrivateUuids == null || !viewer.blockedPrivateUuids.contains(f.other(viewer.uuid)))
                .count());
    }

    /** Whether the two are friends. */
    public CompletionStage<Boolean> areFriends(String one, String other) {
        if (Objects.equals(one, other)) return CompletableFuture.completedFuture(false);
        return storage.supply(() -> store.find(FriendPair.of(one, other), clock.millis())
                .map(Friendship::accepted).orElse(false));
    }

    private FriendResult acceptNow(PlayerData actor, String actorName, PlayerData other, FriendPair pair, long now) {
        if (count(store.listFor(actor.uuid, now), actor.uuid, Kind.FRIEND) >= MAX_FRIENDS) {
            return new FriendResult.FriendLimit(MAX_FRIENDS);
        }
        if (!store.accept(pair, other.uuid, now)) return new FriendResult.NoRequest(other);
        announce(actor, actorName, other, PlayerFriendshipChangedV1Change.ACCEPTED);
        return new FriendResult.Accepted(other);
    }

    private CompletionStage<FriendResult> run(PlayerData actor, PlayerData other, Supplier<FriendResult> action) {
        if (other == null || other.uuid == null || other.uuid.isBlank() || other.uuid.startsWith("merged:")) {
            return CompletableFuture.completedFuture(new FriendResult.NotFound());
        }
        if (Objects.equals(actor.uuid, other.uuid)) {
            return CompletableFuture.completedFuture(new FriendResult.Self());
        }
        return storage.supply(action::get).exceptionally(error -> {
            Log.err("[Friends] Action failed for " + actor.uuid, error);
            return new FriendResult.Unavailable();
        });
    }

    private void announce(PlayerData actor, String actorName, PlayerData other, PlayerFriendshipChangedV1Change change) {
        if (actor.pid < 1) return;
        String name = actorName == null || actorName.isBlank() ? actor.nickname : actorName;
        network.post(new PlayerFriendshipChangedV1(actor.uuid, actor.pid, name == null || name.isBlank() ? "#" + actor.pid : name,
                other.uuid, change, config.server.name));
    }

    private static boolean blocked(PlayerData by, PlayerData whom) {
        return by.blockedPrivateUuids != null && by.blockedPrivateUuids.contains(whom.uuid);
    }

    private enum Kind { FRIEND, OUTGOING }

    private static long count(List<Friendship> friendships, String uuid, Kind kind) {
        return friendships.stream()
                .filter(f -> kind == Kind.FRIEND ? f.accepted() : f.outgoingFor(uuid))
                .count();
    }
}
