package org.xcore.plugin.service.map;

import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.database.repository.MapDataRepository;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.model.MapData;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.session.SessionFixture;
import org.xcore.plugin.session.SessionService;

import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Vote path: shared state mutates immediately, MongoDB writes run behind. */
class MapReputationServiceTest {
    @Test
    @SuppressWarnings("unchecked")
    void handleReputationMutatesSharedStateAndPersistsAsynchronously() {
        var sessionService = mock(SessionService.class);
        var mapRepository = mock(MapDataRepository.class);
        var playerRepository = mock(PlayerDataRepository.class);

        var session = SessionFixture.create(null, new PlayerData("voter", true), null, playerRepository);
        when(sessionService.get(anyString())).thenReturn(session);

        var map = new MapData("Arena", "arena.msav", "Author", "survival");
        map.id = new ObjectId();
        when(mapRepository.isReadOnly()).thenReturn(false);
        var persisted = new CompletableFuture<Boolean>();
        when(mapRepository.applyVoteAsync(eq(map.id), anyInt(), anyDouble(), anyInt(), anyInt())).thenReturn(persisted);

        var fixture = new MapReputationServiceFixture();
        fixture.maps = mapRepository;
        fixture.sessions = sessionService;
        var service = fixture.build();

        service.handleReputation(mindustry.gen.Player.create(), true, false, map);

        // Shared state is updated immediately on the tick thread...
        assertThat(map.like).isEqualTo(1);
        assertThat(map.reputation).isPositive();
        assertThat(session.data.mapVotes).containsEntry(map.id.toString(), true);
        verify(fixture.players).putMapVoteAsync("voter", map.id.toString(), true);
        // ...while persistence is dispatched reactively.
        verify(mapRepository).applyVoteAsync(eq(map.id), anyInt(), anyDouble(), anyInt(), anyInt());

        // Until the vote is saved another press is refused, so the two cannot be stored out of order.
        assertThat(service.handleReputation(mindustry.gen.Player.create(), true, true, map)).isFalse();
        assertThat(map.like).isEqualTo(1);
        persisted.complete(true);

        // A revoked vote is removed from storage too, so it does not come back after a reconnect.
        service.handleReputation(mindustry.gen.Player.create(), true, true, map);
        assertThat(session.data.mapVotes).doesNotContainKey(map.id.toString());
        verify(fixture.players).removeMapVoteAsync("voter", map.id.toString());
    }

    @Test
    void handleReputationDoesNotThrowWhenWriteBehindFails() {
        var sessionService = mock(SessionService.class);
        var mapRepository = mock(MapDataRepository.class);
        var playerRepository = mock(PlayerDataRepository.class);

        var session = SessionFixture.create(null, new PlayerData("voter", true), null, playerRepository);
        when(sessionService.get(anyString())).thenReturn(session);

        var map = new MapData("Arena", "arena.msav", "Author", "survival");
        map.id = new ObjectId();
        when(mapRepository.applyVoteAsync(eq(map.id), anyInt(), anyDouble(), anyInt(), anyInt()))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("mongo timeout")));

        var fixture = new MapReputationServiceFixture();
        fixture.maps = mapRepository;
        fixture.sessions = sessionService;
        var service = fixture.build();

        // Should complete without throwing exception
        service.handleReputation(mindustry.gen.Player.create(), true, false, map);

        verify(mapRepository).applyVoteAsync(eq(map.id), anyInt(), anyDouble(), anyInt(), anyInt());
    }

    @Test
    void handleReputationByPlayerResolvesMapAsynchronouslyWithoutBlockingTick() {
        var sessionService = mock(SessionService.class);
        var mapRepository = mock(MapDataRepository.class);
        var playerRepository = mock(PlayerDataRepository.class);

        var session = SessionFixture.create(null, new PlayerData("voter", true), null, playerRepository);
        when(sessionService.get(anyString())).thenReturn(session);

        var existingData = new MapData("Arena", "arena.msav", "Author", "survival");
        existingData.id = new ObjectId();
        when(mapRepository.findExistingAsync(anyString(), anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.completedFuture(existingData));
        when(mapRepository.applyVoteAsync(eq(existingData.id), anyInt(), anyDouble(), anyInt(), anyInt()))
                .thenReturn(CompletableFuture.completedFuture(true));

        var fixture = new MapReputationServiceFixture();
        fixture.maps = mapRepository;
        fixture.sessions = sessionService;
        var service = fixture.build();

        var oldState = mindustry.Vars.state;
        mindustry.Vars.state = new mindustry.core.GameState();
        var map = new mindustry.maps.Map(new arc.files.Fi("arena.msav"), 10, 10,
                arc.struct.StringMap.of("name", "Arena", "author", "Author"), true);
        mindustry.Vars.state.map = map;
        var rules = new mindustry.game.Rules();
        mindustry.Vars.state.rules = rules;

        try {
            service.handleReputation(mindustry.gen.Player.create(), true);

            // Verified: findOrCreate is NEVER invoked synchronously on tick!
            verify(mapRepository, never()).findOrCreate(anyString(), anyString(), anyString(), anyString());
            verify(mapRepository).findExistingAsync(eq("Arena"), eq("arena.msav"), eq("Author"), anyString());
        } finally {
            mindustry.Vars.state = oldState;
        }
    }

    @Test
    void handleReputationWithRevocationDecreasesStatsAndRemovesVoteFromSession() {
        var sessionService = mock(SessionService.class);
        var mapRepository = mock(MapDataRepository.class);
        var playerRepository = mock(PlayerDataRepository.class);

        var session = SessionFixture.create(null, new PlayerData("voter", true), null, playerRepository);
        when(sessionService.get(anyString())).thenReturn(session);

        var map = new MapData("Arena", "arena.msav", "Author", "survival");
        map.id = new ObjectId();
        map.like = 5;
        map.reputation = 10;
        session.data.mapVotes.put(map.id.toString(), true);

        when(mapRepository.applyVoteAsync(eq(map.id), eq(-1), anyDouble(), eq(-1), eq(0)))
                .thenReturn(CompletableFuture.completedFuture(true));

        var fixture = new MapReputationServiceFixture();
        fixture.maps = mapRepository;
        fixture.sessions = sessionService;
        var service = fixture.build();

        service.handleReputation(mindustry.gen.Player.create(), true, true, map);

        assertThat(map.like).isEqualTo(4);
        assertThat(map.reputation).isEqualTo(9);
        assertThat(session.data.mapVotes).doesNotContainKey(map.id.toString());
        verify(mapRepository).applyVoteAsync(eq(map.id), eq(-1), anyDouble(), eq(-1), eq(0));
    }

    @Test
    void handleReputationRevokingDislikeRestoresPopularityPositively() {
        var sessionService = mock(SessionService.class);
        var mapRepository = mock(MapDataRepository.class);
        var playerRepository = mock(PlayerDataRepository.class);

        var session = SessionFixture.create(null, new PlayerData("voter", true), null, playerRepository);
        when(sessionService.get(anyString())).thenReturn(session);

        var map = new MapData("Arena", "arena.msav", "Author", "survival");
        map.id = new ObjectId();
        map.dislike = 2;
        map.popularity = 10.0;
        map.reputation = 5;
        session.data.mapVotes.put(map.id.toString(), false); // voter previously disliked

        when(mapRepository.applyVoteAsync(eq(map.id), eq(1), eq(2.0), eq(0), eq(-1)))
                .thenReturn(CompletableFuture.completedFuture(true));

        var fixture = new MapReputationServiceFixture();
        fixture.maps = mapRepository;
        fixture.sessions = sessionService;
        var service = fixture.build();

        service.handleReputation(mindustry.gen.Player.create(), false, true, map);

        assertThat(map.dislike).isEqualTo(1);
        assertThat(map.popularity).isEqualTo(12.0); // Restored +2.0, NOT penalized -2.0!
        assertThat(map.reputation).isEqualTo(6);
        assertThat(session.data.mapVotes).doesNotContainKey(map.id.toString());
        verify(mapRepository).applyVoteAsync(eq(map.id), eq(1), eq(2.0), eq(0), eq(-1));
    }

    @Test
    void handleReputationRollsBackOptimisticMutationWhenPersistenceFails() {
        var sessionService = mock(SessionService.class);
        var mapRepository = mock(MapDataRepository.class);
        var playerRepository = mock(PlayerDataRepository.class);

        var session = SessionFixture.create(null, new PlayerData("voter", true), null, playerRepository);
        when(sessionService.get(anyString())).thenReturn(session);

        var map = new MapData("Arena", "arena.msav", "Author", "survival");
        map.id = new ObjectId();
        map.like = 0;
        map.reputation = 0;
        var failedFuture = new CompletableFuture<Boolean>();
        failedFuture.completeExceptionally(new RuntimeException("database timeout"));
        when(mapRepository.applyVoteAsync(any(), anyInt(), anyDouble(), anyInt(), anyInt()))
                .thenReturn(failedFuture);

        var fixture = new MapReputationServiceFixture();
        fixture.maps = mapRepository;
        fixture.sessions = sessionService;
        var service = fixture.build();

        service.handleReputation(mindustry.gen.Player.create(), true, false, map);

        // The player's stored vote is taken back too, or the map could be voted on again after a reconnect.
        var order = inOrder(fixture.players, mapRepository);
        order.verify(fixture.players).putMapVoteAsync("voter", map.id.toString(), true);
        order.verify(mapRepository).applyVoteAsync(any(), anyInt(), anyDouble(), anyInt(), anyInt());
        order.verify(fixture.players).removeMapVoteAsync("voter", map.id.toString());

        // Rolled back because persistence failed!
        assertThat(map.like).isZero();
        assertThat(map.reputation).isZero();
        assertThat(session.data.mapVotes).doesNotContainKey(map.id.toString());
    }

    @Test
    void aVoteThatCannotBeStoredOnThePlayerIsNotCountedOnTheMap() {
        var fixture = new MapReputationServiceFixture();
        var session = SessionFixture.create(null, new PlayerData("voter", true), null, fixture.players);
        when(fixture.sessions.get(anyString())).thenReturn(session);
        when(fixture.players.putMapVoteAsync(anyString(), anyString(), anyBoolean()))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("offline")));
        var map = new MapData("Arena", "arena.msav", "Author", "survival");
        map.id = new ObjectId();

        fixture.build().handleReputation(mindustry.gen.Player.create(), true, false, map);

        verify(fixture.maps, never()).applyVoteAsync(any(), anyInt(), anyDouble(), anyInt(), anyInt());
        assertThat(map.like).isZero();
        assertThat(session.data.mapVotes).isEmpty();
    }
}
