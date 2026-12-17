package org.xcore.plugin.social.friends;

import mindustry.gen.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.InlineStorageExecutor;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.service.ServerRegistryService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.protocol.generated.messages.identity.IdentityMessages.PlayerFriendInviteV1;
import org.xcore.protocol.generated.messages.identity.IdentityMessages.PlayerFriendshipChangedV1;
import org.xcore.protocol.generated.messages.identity.IdentityMessages.PlayerPresenceChangedV1;
import org.xcore.protocol.generated.messages.identity.PlayerFriendshipChangedV1Change;
import org.xcore.protocol.generated.messages.identity.PlayerPresenceChangedV1State;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static java.util.concurrent.CompletableFuture.completedFuture;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FriendNotifierTest {

    private final FriendService friends = mock(FriendService.class);
    private final SessionService sessions = mock(SessionService.class);
    private final Localization bob = mock(Localization.class);
    private Session bobSession;
    private FriendNotifier notifier;

    @BeforeEach
    void setUp() {
        TomlXcoreConfig config = new TomlXcoreConfig();
        config.server.name = "hub";
        NetworkService network = mock(NetworkService.class);
        notifier = new FriendNotifier(network, friends, sessions, new ServerRegistryService(config, network), config,
                new Async(InlineStorageExecutor.create(), Runnable::run));

        bobSession = mock(Session.class);
        bobSession.player = Player.create();
        bobSession.data = PlayerData.builder().uuid("uuid-bob").pid(2).nickname("Bob").build();
        when(bobSession.locale()).thenReturn(bob);
        when(sessions.getActive("uuid-bob")).thenReturn(bobSession);
        when(friends.friendsOf("uuid-ann")).thenReturn(completedFuture(List.of("uuid-bob", "uuid-gone")));
    }

    @Test
    void friendsHereHearThatAFriendCameOnlineElsewhere() {
        notifier.onPresence(presence("pvp", PlayerPresenceChangedV1State.ONLINE, null, true));
        verify(bob).send(eq("friend-notice-online-on"), anyMap());
    }

    @Test
    void aFriendWhoHidesTheServerIsOnlyOnline() {
        notifier.onPresence(presence("pvp", PlayerPresenceChangedV1State.ONLINE, null, false));
        verify(bob).send(eq("friend-notice-online"), anyMap());
    }

    @Test
    void aMoveIsNewsOnlyWhereTheFriendLeft() {
        notifier.onPresence(presence("pvp", PlayerPresenceChangedV1State.MOVED, "survival", true));
        verify(friends, never()).friendsOf(anyString());

        notifier.onPresence(presence("pvp", PlayerPresenceChangedV1State.MOVED, "hub", true));
        verify(bob).send(eq("friend-notice-moved"), anyMap());
    }

    @Test
    void noticesFollowTheChoiceOfThePlayer() {
        bobSession.data.friendNotices = "invites";
        notifier.onPresence(presence("pvp", PlayerPresenceChangedV1State.ONLINE, null, true));
        notifier.onFriendship(new PlayerFriendshipChangedV1("uuid-ann", 1, "Ann", "uuid-bob",
                PlayerFriendshipChangedV1Change.REQUESTED, "pvp"));
        verify(bob, never()).send(eq("friend-notice-online-on"), anyMap());
        verify(bob).send(eq("friend-notice-request"), anyMap());

        bobSession.data.friendNotices = "off";
        notifier.onInvite(new PlayerFriendInviteV1("uuid-ann", 1, "Ann", "uuid-bob", "pvp"));
        verify(bob, never()).send(eq("friend-notice-invite"), anyMap());
    }

    @Test
    void anInviteFromABlockedPlayerIsDropped() {
        bobSession.data.blockedPrivateUuids = new HashSet<>(Set.of("uuid-ann"));
        notifier.onInvite(new PlayerFriendInviteV1("uuid-ann", 1, "Ann", "uuid-bob", "pvp"));
        verify(bob, never()).send(any(), anyMap());

        bobSession.data.blockedPrivateUuids = null;
        notifier.onInvite(new PlayerFriendInviteV1("uuid-ann", 1, "Ann", "uuid-bob", "pvp"));
        verify(bob).send(eq("friend-notice-invite"), anyMap());
    }

    @Test
    void aPlayerWhoArrivesHereHearsOfWaitingRequests() {
        when(sessions.getActive("uuid-ann")).thenReturn(bobSession);
        when(friends.pendingFor(bobSession.data)).thenReturn(completedFuture(2));
        notifier.onPresence(presence("hub", PlayerPresenceChangedV1State.ONLINE, null, true));
        verify(bob).send(eq("friend-notice-pending"), anyMap());
    }

    private static PlayerPresenceChangedV1 presence(String server, PlayerPresenceChangedV1State state, String previous,
                                                    boolean showServer) {
        return new PlayerPresenceChangedV1("uuid-ann", 1, "Ann", server, state, previous, showServer);
    }
}
