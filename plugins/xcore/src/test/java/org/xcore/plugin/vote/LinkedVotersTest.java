package org.xcore.plugin.vote;

import arc.Application;
import arc.Core;
import arc.files.Fi;
import com.ospx.flubundle.Bundle;
import mindustry.entities.EntityGroup;
import mindustry.gen.Groups;
import mindustry.gen.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.event.RoundScope;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.permission.PermissionService;
import org.xcore.plugin.security.alts.OnlineLinks;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The votekick of ticket #2323: two accounts of one player and a friend against one player. */
class LinkedVotersTest {
    private final OnlineLinks links = mock(OnlineLinks.class);
    private final SessionService sessions = mock(SessionService.class);
    private final VoteService service = new VoteService(new RoundScope());
    private Application originalApp;
    private EntityGroup<Player> originalPlayers;
    private Player first;
    private Player second;
    private Player friend;
    private VoteKick kick;

    @BeforeEach
    void setUp() {
        originalApp = Core.app;
        originalPlayers = Groups.player;
        Core.app = mock(Application.class);
        Groups.player = new EntityGroup<>(Player.class, false, false);
        first = player(1, "67");
        second = player(2, "68");
        friend = player(3, "friend");
        Player target = player(4, "target");
        when(links.linked(first, second)).thenReturn(true);
        when(links.linked(second, first)).thenReturn(true);

        var config = new TomlSecretsConfig();
        config.moderation.votekick.voteDurationSeconds = 10_000f;
        kick = new VoteKick(first, target, "grief", new Bundle(Locale.ENGLISH), sessions, mock(NetworkService.class),
                service, new TomlXcoreConfig(), config, new LinkedVoters(links, sessions, mock(PermissionService.class)));
        service.startVote(kick);
    }

    @AfterEach
    void tearDown() {
        service.stop();
        Core.app = originalApp;
        Groups.player = originalPlayers;
    }

    private Player player(int id, String name) {
        Player player = mock(Player.class);
        player.id = id;
        when(player.uuid()).thenReturn(name);
        when(player.plainName()).thenReturn(name);
        when(player.coloredName()).thenReturn(name);
        Session session = mock(Session.class);
        Localization locale = mock(Localization.class);
        when(session.locale()).thenReturn(locale);
        when(sessions.get(player)).thenReturn(session);
        Groups.player.add(player);
        return player;
    }

    private Localization told(Player player) {
        return sessions.get(player).locale();
    }

    @Test
    void linkedAccountsHaveOneVoteBetweenThem() {
        kick.vote(first, 1);
        kick.vote(friend, 1);
        kick.vote(second, 1);

        assertThat(kick.votes()).isEqualTo(2);
        assertThat(kick.votesRequired()).isEqualTo(3);
        verify(Core.app, never()).post(any());
        verify(told(second)).send(eq("error-vote-linked"), anyMap());
    }

    @Test
    void aLinkedVoteAgainstDoesNotCountEither() {
        kick.vote(first, 1);
        kick.vote(second, -1);
        assertThat(kick.votes()).isEqualTo(1);
    }

    @Test
    void staffAreToldOncePerAccount() {
        kick.vote(first, 1);
        kick.vote(second, 1);
        kick.vote(second, 1);
        verify(sessions, times(1)).broadcastFiltered(eq("alts-votekick"), anyMap(), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void theNoticeShowsACommandThatCanBeTyped() {
        sessions.get(second).data = PlayerData.builder().uuid("68").pid(445726).build();
        kick.vote(first, 1);
        kick.vote(second, 1);

        ArgumentCaptor<Map<String, Object>> args = ArgumentCaptor.forClass(Map.class);
        verify(sessions).broadcastFiltered(eq("alts-votekick"), args.capture(), any());
        var bundle = new Bundle(Locale.ENGLISH);
        bundle.addSource(new Fi("src/main/resources/bundles"));
        for (Locale locale : List.of(Locale.ENGLISH, Locale.of("ru"), Locale.of("uk", "UA"))) {
            assertThat(bundle.format(locale, "alts-votekick", args.getValue())).contains("/alts #445726[]");
        }
    }

    @Test
    void theVoteIsFreeAgainOnceTheLinkedAccountLeft() {
        kick.vote(first, 1);
        kick.left(first);
        kick.vote(second, 1);
        assertThat(kick.voted.containsKey(first.id)).isFalse();
        assertThat(kick.voted.get(second.id)).isEqualTo(1);
        assertThat(kick.votes()).isEqualTo(1);
    }

    @Test
    void nobodyVotesBeforeTheirJoinIsChecked() {
        when(links.checking(eq(friend), any())).thenReturn(true);
        kick.vote(friend, 1);
        kick.vote(friend, -1);
        assertThat(kick.voted.containsKey(friend.id)).isFalse();
        verify(told(friend), times(2)).send(eq("error-votekick-checking"), anyMap());

        when(links.checking(eq(friend), any())).thenReturn(false);
        kick.vote(friend, 1);
        assertThat(kick.votes()).isEqualTo(1);
    }

    @Test
    void anAccountLinkedToABannedOneMayOnlyVoteAgainst() {
        when(links.linkedToBanned(friend)).thenReturn(true);

        kick.vote(friend, 1);
        assertThat(kick.voted.containsKey(friend.id)).isFalse();
        verify(told(friend)).send(eq("error-votekick-not-allowed"), anyMap());

        kick.vote(friend, -1);
        assertThat(kick.votes()).isEqualTo(-1);
    }
}
