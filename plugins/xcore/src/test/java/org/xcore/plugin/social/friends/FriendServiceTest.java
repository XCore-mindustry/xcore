package org.xcore.plugin.social.friends;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.concurrent.InlineStorageExecutor;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.service.NetworkService;
import org.xcore.protocol.generated.messages.identity.IdentityMessages.PlayerFriendshipChangedV1;
import org.xcore.protocol.generated.messages.identity.PlayerFriendshipChangedV1Change;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FriendServiceTest {

    private static final long NOW = 1_800_000_000_000L;

    private final InMemoryFriendStore store = new InMemoryFriendStore();
    private final PlayerDataRepository players = mock(PlayerDataRepository.class);
    private final NetworkService network = mock(NetworkService.class);
    private FriendService friends;

    private final PlayerData ann = player("uuid-ann", 1, "Ann");
    private final PlayerData bob = player("uuid-bob", 2, "Bob");

    @BeforeEach
    void setUp() {
        TomlXcoreConfig config = new TomlXcoreConfig();
        config.server.name = "hub";
        friends = new FriendService(store, players, InlineStorageExecutor.create(), network, config,
                Clock.fixed(Instant.ofEpochMilli(NOW), ZoneOffset.UTC));
        when(players.findByUuids(anyList())).thenReturn(List.of(ann, bob));
    }

    @Test
    void aRequestWaitsUntilTheOtherAccepts() {
        assertThat(result(friends.request(ann, "Ann", bob))).isInstanceOf(FriendResult.Requested.class);
        assertThat(friends.areFriends(ann.uuid, bob.uuid).toCompletableFuture().join()).isFalse();
        verify(network).post(changed(PlayerFriendshipChangedV1Change.REQUESTED, bob.uuid));

        assertThat(result(friends.accept(bob, "Bob", ann))).isInstanceOf(FriendResult.Accepted.class);
        assertThat(friends.areFriends(ann.uuid, bob.uuid).toCompletableFuture().join()).isTrue();
        verify(network).post(new PlayerFriendshipChangedV1(bob.uuid, 2, "Bob", ann.uuid,
                PlayerFriendshipChangedV1Change.ACCEPTED, "hub"));
    }

    @Test
    void askingEachOtherMakesFriendsAtOnce() {
        friends.request(ann, "Ann", bob);
        assertThat(result(friends.request(bob, "Bob", ann))).isInstanceOf(FriendResult.Accepted.class);
        assertThat(store.all()).singleElement().satisfies(f -> assertThat(f.accepted()).isTrue());
    }

    @Test
    void aSecondRequestIsRefused() {
        friends.request(ann, "Ann", bob);
        assertThat(result(friends.request(ann, "Ann", bob))).isInstanceOf(FriendResult.AlreadyRequested.class);
    }

    @Test
    void closedRequestsAndSelfAreRefused() {
        bob.friendRequests = false;
        assertThat(result(friends.request(ann, "Ann", bob))).isInstanceOf(FriendResult.RequestsClosed.class);
        assertThat(result(friends.request(ann, "Ann", ann))).isInstanceOf(FriendResult.Self.class);
        assertThat(store.all()).isEmpty();
    }

    @Test
    void aPlayerTheActorBlockedCannotBeAsked() {
        ann.blockedPrivateUuids = new HashSet<>(Set.of(bob.uuid));
        assertThat(result(friends.request(ann, "Ann", bob))).isInstanceOf(FriendResult.YouBlocked.class);
    }

    @Test
    void aPlayerWhoBlockedTheActorIsNotTold() {
        bob.blockedPrivateUuids = new HashSet<>(Set.of(ann.uuid));
        assertThat(result(friends.request(ann, "Ann", bob))).isInstanceOf(FriendResult.Requested.class);
        verify(network, never()).post(any());
        // and their list does not show the request
        assertThat(friends.list(bob).toCompletableFuture().join().incoming()).isEmpty();
        assertThat(friends.pendingFor(bob).toCompletableFuture().join()).isZero();

        // Asking back while the block holds does not accept the unseen request.
        assertThat(result(friends.request(bob, "Bob", ann))).isInstanceOf(FriendResult.YouBlocked.class);
        assertThat(store.all()).singleElement().satisfies(f -> assertThat(f.accepted()).isFalse());
    }

    @Test
    void outgoingRequestsAreLimited() {
        for (int i = 0; i < FriendService.MAX_OUTGOING; i++) {
            store.put(Friendship.request(ann.uuid, "uuid-other-" + i, NOW, NOW + 1000));
        }
        assertThat(result(friends.request(ann, "Ann", bob))).isEqualTo(new FriendResult.TooManyRequests(FriendService.MAX_OUTGOING));
    }

    @Test
    void declineCancelAndRemove() {
        friends.request(ann, "Ann", bob);
        assertThat(result(friends.decline(bob, ann))).isInstanceOf(FriendResult.Declined.class);
        assertThat(result(friends.decline(bob, ann))).isInstanceOf(FriendResult.NoRequest.class);

        friends.request(ann, "Ann", bob);
        assertThat(result(friends.cancel(bob, ann))).isInstanceOf(FriendResult.NoRequest.class);
        assertThat(result(friends.cancel(ann, bob))).isInstanceOf(FriendResult.Cancelled.class);

        assertThat(result(friends.remove(ann, "Ann", bob))).isInstanceOf(FriendResult.NotFriends.class);
        friends.request(ann, "Ann", bob);
        friends.accept(bob, "Bob", ann);
        assertThat(result(friends.remove(ann, "Ann", bob))).isInstanceOf(FriendResult.Removed.class);
        assertThat(store.all()).isEmpty();
    }

    @Test
    void forgettingEndsAFriendship() {
        friends.request(ann, "Ann", bob);
        friends.accept(bob, "Bob", ann);
        assertThat(friends.forget(ann, "Ann", bob).toCompletableFuture().join()).isTrue();
        assertThat(friends.friendsOf(ann.uuid).toCompletableFuture().join()).isEmpty();
    }

    @Test
    void aLapsedRequestIsGoneAndCanBeSentAgain() {
        store.put(Friendship.request(ann.uuid, bob.uuid, NOW - 10_000, NOW - 1));
        assertThat(friends.list(bob).toCompletableFuture().join().incoming()).isEmpty();
        assertThat(result(friends.request(ann, "Ann", bob))).isInstanceOf(FriendResult.Requested.class);
    }

    @Test
    void theListSortsFriendsAndRequests() {
        PlayerData cat = player("uuid-cat", 3, "Cat");
        when(players.findByUuids(anyList())).thenReturn(List.of(bob, cat));
        friends.request(ann, "Ann", bob);
        friends.accept(bob, "Bob", ann);
        friends.request(cat, "Cat", ann);

        FriendList list = friends.list(ann).toCompletableFuture().join();
        assertThat(list.friends()).extracting(FriendList.Entry::uuid).containsExactly(bob.uuid);
        assertThat(list.incoming()).extracting(FriendList.Entry::uuid).containsExactly(cat.uuid);
        assertThat(list.outgoing()).isEmpty();
        assertThat(friends.pendingFor(ann).toCompletableFuture().join()).isEqualTo(1);
    }

    @Test
    void mergedPlayersCannotBeAsked() {
        PlayerData merged = player("merged:uuid-old", 9, "Old");
        assertThat(result(friends.request(ann, "Ann", merged))).isInstanceOf(FriendResult.NotFound.class);
        assertThat(result(friends.request(ann, "Ann", null))).isInstanceOf(FriendResult.NotFound.class);
    }

    private static FriendResult result(java.util.concurrent.CompletionStage<FriendResult> stage) {
        return stage.toCompletableFuture().join();
    }

    private static PlayerFriendshipChangedV1 changed(PlayerFriendshipChangedV1Change change, String target) {
        return new PlayerFriendshipChangedV1("uuid-ann", 1, "Ann", target, change, "hub");
    }

    private static PlayerData player(String uuid, int pid, String name) {
        return PlayerData.builder().uuid(uuid).pid(pid).nickname(name).build();
    }
}
