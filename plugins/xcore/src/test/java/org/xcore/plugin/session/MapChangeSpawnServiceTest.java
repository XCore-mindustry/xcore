package org.xcore.plugin.session;

import mindustry.core.GameState.State;
import mindustry.core.NetServer;
import mindustry.game.EventType;
import mindustry.game.Team;
import mindustry.gen.Groups;
import mindustry.gen.PlayerSpawnCallPacket;
import mindustry.gen.Unit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.event.EventSubscriptions;
import org.xcore.testkit.fixtures.HeadlessWorld;
import org.xcore.testkit.fixtures.MockPlayer;
import org.xcore.testkit.fixtures.junit.WithHeadlessWorld;

import java.util.ArrayList;
import java.util.List;

import static mindustry.Vars.state;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Drives Mindustry's own {@code NetServer.connectConfirm}, the packet a client sends once it has loaded a world. */
@WithHeadlessWorld(width = 32, height = 32)
class MapChangeSpawnServiceTest {
    private final ObserverService observers = mock(ObserverService.class);
    private final MapChangeSpawnService service = new MapChangeSpawnService(observers);
    private final EventSubscriptions joins = new EventSubscriptions();

    @BeforeEach
    void setUp() {
        service.init();
    }

    @AfterEach
    void tearDown() {
        service.shutdownEventSubscriptions();
        joins.close();
    }

    @Test
    @DisplayName("a player gets a unit at the core of their team as soon as they have loaded the next map")
    void mapChange_spawnsAtOnce(HeadlessWorld world) {
        world.addCore(Team.sharded, 5, 5);
        var core = world.addCore(Team.crux, 20, 20);
        MockPlayer player = afterMapChange(world, Team.crux);

        NetServer.connectConfirm(player.player());

        assertThat(player.player().dead()).isFalse();
        assertThat(player.unit().team).isEqualTo(Team.crux);
        assertThat(player.unit().dst(core)).isZero();
        assertThat(player.unit().spawnedByCore).isTrue();
    }

    @Test
    @DisplayName("the unit does not wait for a paused game, as in the countdown of a Hexed round")
    void mapChange_spawnsWhilePaused(HeadlessWorld world) {
        world.addCore(Team.sharded, 5, 5);
        state.set(State.paused);
        MockPlayer player = afterMapChange(world, Team.sharded);

        NetServer.connectConfirm(player.player());

        assertThat(player.player().dead()).isFalse();
    }

    @Test
    @DisplayName("a second confirmation, sent twice or after /sync, keeps the unit and spawns no other")
    void secondConfirmation_keepsTheUnit(HeadlessWorld world) {
        world.addCore(Team.sharded, 5, 5);
        MockPlayer player = afterMapChange(world, Team.sharded);
        NetServer.connectConfirm(player.player());
        Unit unit = player.unit();

        NetServer.connectConfirm(player.player());

        assertThat(player.unit()).isSameAs(unit);
        assertThat(player.sentPackets(PlayerSpawnCallPacket.class)).hasSize(1);
    }

    @Test
    @DisplayName("a spectator gets no unit, though the reload has put them on a regular team")
    void spectator_getsNoUnit(HeadlessWorld world) {
        world.addCore(Team.sharded, 5, 5);
        MockPlayer player = afterMapChange(world, Team.sharded);
        when(observers.isObserving(player.player())).thenReturn(true);

        NetServer.connectConfirm(player.player());

        assertThat(player.player().dead()).isTrue();
        assertThat(player.sentPackets(PlayerSpawnCallPacket.class)).isEmpty();
    }

    @Test
    @DisplayName("a player whose team has no core gets no unit and does not take one from another team")
    void teamWithoutCore_getsNoUnit(HeadlessWorld world) {
        world.addCore(Team.sharded, 5, 5);
        MockPlayer player = afterMapChange(world, Team.crux);

        NetServer.connectConfirm(player.player());

        assertThat(player.player().dead()).isTrue();
        assertThat(Groups.unit.size()).isZero();
    }

    @Test
    @DisplayName("a joining player gets their unit from Mindustry, after the join handlers have run")
    void join_isLeftToMindustry(HeadlessWorld world) {
        world.addCore(Team.sharded, 5, 5);
        List<Boolean> deadAtJoin = new ArrayList<>();
        joins.on(EventType.PlayerJoin.class, event -> deadAtJoin.add(event.player.dead()));

        MockPlayer player = world.join("Newcomer", Team.sharded);

        assertThat(deadAtJoin).containsExactly(true);
        assertThat(player.player().dead()).isFalse();
        assertThat(player.sentPackets(PlayerSpawnCallPacket.class)).hasSize(1);
    }

    /** A player as {@code WorldReloader} leaves them: still connected, on their new team, without a unit. */
    private static MockPlayer afterMapChange(HeadlessWorld world, Team team) {
        MockPlayer player = world.addPlayer(b -> b.name("Player").team(team).autoAdd(false));
        assertThat(player.con().hasConnected).isTrue();
        assertThat(player.player().dead()).isTrue();
        return player;
    }
}
