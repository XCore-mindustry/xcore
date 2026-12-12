package org.xcore.plugin.service;

import com.ospx.flubundle.Bundle;
import mindustry.gen.Player;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.database.repository.EventDataRepository;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.model.EventData;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.vote.VoteEventFactory;
import org.xcore.plugin.vote.VoteService;

import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class EventServiceTest {
    private final PlayerDataRepository players = mock(PlayerDataRepository.class);
    private final EventDataRepository events = mock(EventDataRepository.class);
    private final SessionService sessions = mock(SessionService.class);
    private final Async async = mock(Async.class);
    private final EventService service = new EventService(events, sessions, players,
            mock(VoteService.class), mock(VoteEventFactory.class), async, mock(EventRotation.class));
    private final Player player = Player.create();
    private final Session session = new Session(new TomlSecretsConfig(), mock(Bundle.class),
            null, players, null, new PlayerData("voter", true));
    private final EventData event = new EventData();
    private final CompletableFuture<Boolean> first = new CompletableFuture<>();

    EventServiceTest() {
        session.localization = mock(Localization.class);
        when(sessions.get(player.uuid())).thenReturn(session);
        event.id = new ObjectId();
        when(players.putEventVoteAsync(anyString(), anyString(), anyBoolean()))
                .thenAnswer(call -> CompletableFuture.completedFuture(true));
        when(players.putEventVoteAsync("voter", event.id.toString(), true)).thenReturn(first);
    }

    @Test
    void changesImmediatelyButPersistsInOrderAndIgnoresDuplicates() {
        String id = event.id.toString();
        assertThat(service.handleReputation(player, true, event)).isTrue();
        assertThat(service.handleReputation(player, true, event)).isFalse();
        assertThat(service.handleReputation(player, false, event)).isTrue();

        assertThat(session.data.eventVotes).containsEntry(id, false);
        assertThat(event.like).isZero();
        assertThat(event.dislike).isOne();
        verify(players).putEventVoteAsync("voter", id, true);
        verify(players, never()).putEventVoteAsync("voter", id, false);
        var tasks = org.mockito.ArgumentCaptor.forClass(Runnable.class);
        verify(async, times(2)).run(tasks.capture());
        tasks.getAllValues().forEach(Runnable::run);
        verify(events).applyVote(event.id, 1, 0);
        verify(events).applyVote(event.id, -1, 1);

        first.complete(true);
        verify(players).putEventVoteAsync("voter", id, false);
        verifyNoMoreInteractions(players);
    }

    @Test
    void completingTheFirstWriteKeepsTheSecondInFrontOfTheThird() {
        String id = event.id.toString();
        var second = new CompletableFuture<Boolean>();
        when(players.putEventVoteAsync("voter", id, false)).thenReturn(second);
        service.handleReputation(player, true, event);
        service.handleReputation(player, false, event);
        first.complete(true);
        verify(players).putEventVoteAsync("voter", id, false);

        service.handleReputation(player, true, event);
        verify(players).putEventVoteAsync("voter", id, true);
        second.complete(true);
        verify(players, times(2)).putEventVoteAsync("voter", id, true);
    }

    @Test
    void independentEventsProceedAndFailedWriteDoesNotBlockNextChoice() {
        var other = new EventData();
        other.id = new ObjectId();
        service.handleReputation(player, true, event);
        service.handleReputation(player, false, event);
        service.handleReputation(player, true, other);
        verify(players).putEventVoteAsync("voter", other.id.toString(), true);
        verify(players, never()).putEventVoteAsync("voter", event.id.toString(), false);

        first.completeExceptionally(new IllegalStateException("offline"));
        verify(players).putEventVoteAsync("voter", event.id.toString(), false);
    }
}
