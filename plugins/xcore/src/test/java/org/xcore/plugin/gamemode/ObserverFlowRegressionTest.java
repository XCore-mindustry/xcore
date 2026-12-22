package org.xcore.plugin.gamemode;

import arc.Events;
import mindustry.game.EventType;
import mindustry.game.Team;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.InlineStorageExecutor;
import org.xcore.plugin.service.network.RedisObserverStateStore;
import org.xcore.plugin.session.ObserverService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.testkit.fixtures.HeadlessWorld;
import org.xcore.testkit.fixtures.MockPlayer;
import org.xcore.testkit.fixtures.junit.WithHeadlessWorld;

import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@WithHeadlessWorld(width = 32, height = 32)
class ObserverFlowRegressionTest {

    @Test
    @DisplayName("restore keeps observer off derelict team and assigns observer team")
    void restore_keepsObserverOffDerelictTeam(HeadlessWorld world) {
        SessionService sessionService = mock(SessionService.class);
        RedisObserverStateStore observerStateStore = mock(RedisObserverStateStore.class);

        when(observerStateStore.getAsync("uuid-1")).thenReturn(CompletableFuture.completedFuture(
                new RedisObserverStateStore.CachedObserverState(Team.crux.id, System.currentTimeMillis())
        ));
        when(observerStateStore.resolveReturnTeam(any())).thenReturn(Team.crux);

        ObserverService observerService = new ObserverService(sessionService, observerStateStore,
                new Async(InlineStorageExecutor.create(), Runnable::run));

        MockPlayer player = world.addPlayer(b -> b.uuid("uuid-1").name("ObserverTester"));

        observerService.restore(player.player());

        assertThat(player.team()).isNotEqualTo(Team.derelict);
        assertThat(player.team().id).isEqualTo(255);
    }

    @Test
    @DisplayName("observer moved to a team by a map change goes back to the observer team")
    void update_reappliesObserverTeamAfterMapChange(HeadlessWorld world) {
        SessionService sessionService = mock(SessionService.class);
        ObserverService observerService = new ObserverService(sessionService, mock(RedisObserverStateStore.class),
                new Async(InlineStorageExecutor.create(), Runnable::run));
        MockPlayer player = world.addPlayer(b -> b.uuid("uuid-2").name("ObserverTester"));
        Session session = mock(Session.class);
        when(session.observing()).thenReturn(true);
        when(sessionService.get(player.player())).thenReturn(session);

        observerService.init();
        try {
            // WorldReloader.end assigns a real team to everyone after the new map starts
            player.player().team(Team.sharded);
            Events.fire(EventType.Trigger.update);
        } finally {
            observerService.shutdownEventSubscriptions();
        }

        assertThat(player.team().id).isEqualTo(255);
    }
}
