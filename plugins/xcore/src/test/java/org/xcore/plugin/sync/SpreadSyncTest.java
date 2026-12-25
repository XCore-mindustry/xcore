package org.xcore.plugin.sync;

import arc.Core;
import arc.Graphics;
import arc.struct.IntSeq;
import arc.struct.Seq;
import arc.util.Log;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.content.UnitTypes;
import mindustry.core.GameState;
import mindustry.core.NetServer;
import mindustry.entities.units.BuildPlan;
import mindustry.game.FogControl;
import mindustry.game.Team;
import mindustry.game.Universe;
import mindustry.gen.ClientPlanSnapshotReceivedCallPacket;
import mindustry.gen.EntitySnapshotCallPacket;
import mindustry.gen.Groups;
import mindustry.gen.HiddenSnapshotCallPacket;
import mindustry.gen.Player;
import mindustry.gen.StateSnapshotCallPacket;
import mindustry.gen.WorldLabel;
import mindustry.net.Administration.Config;
import mindustry.net.NetConnection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.model.enums.Feature;
import org.xcore.testkit.fixtures.HeadlessWorld;
import org.xcore.testkit.fixtures.MockNet;
import org.xcore.testkit.fixtures.MockNetConnection;
import org.xcore.testkit.fixtures.MockPlayer;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;

class SpreadSyncTest {
    /** Long enough that Mindustry's own clock, which the test cannot turn, never runs it out. */
    private static final int INTERVAL = 60_000;
    private static final int TICKS = 12;
    /** Ticks of this length in one round of plan previews, which is always half a second. */
    private static final int PLAN_TICKS = 30;

    private final TomlXcoreConfig config = new TomlXcoreConfig();
    private final FogControl previousFog = Vars.fogControl;
    private final Universe previousUniverse = Vars.universe;
    private final Graphics previousGraphics = Core.graphics;
    private final Log.LogHandler previousLog = Log.logger;
    private final List<String> errors = new ArrayList<>();
    private final List<Object> reliable = new ArrayList<>();
    private HeadlessWorld world;
    private SpreadSync sync;
    private long nanos = 1L << 50;

    @BeforeEach
    void setUp() {
        world = HeadlessWorld.create(50, 50);
        Vars.net = new MockNet() {
            @Override
            public void send(Object object, Iterable<NetConnection> connections, boolean isReliable) {
                if (isReliable) reliable.add(object);
                if (object instanceof HiddenSnapshotCallPacket hidden) {
                    var copy = new HiddenSnapshotCallPacket(); // the server reuses the list
                    copy.ids = new IntSeq(hidden.ids);
                    object = copy;
                }
                super.send(object, connections, isReliable);
            }
        };
        Vars.state.set(GameState.State.playing);
        Vars.fogControl = mock(FogControl.class); // no team sees another's units
        Vars.universe = mock(Universe.class);
        Core.graphics = mock(Graphics.class);
        Config.snapshotInterval.set(INTERVAL);
        Log.logger = (level, text) -> {
            if (level == Log.LogLevel.err) errors.add(text);
        };
        world.addCore(Team.sharded, 25, 25);
        Vars.state.rules.unitCap = 100;
        for (int i = 0; i < 60; i++) {
            world.spawnUnit(UnitTypes.dagger, i % 2 == 0 ? Team.sharded : Team.crux, 40 + i * 4, 200);
        }
        sync = new SpreadSync(config, () -> nanos);
    }

    @AfterEach
    void tearDown() {
        Vars.fogControl = previousFog;
        Vars.universe = previousUniverse;
        Core.graphics = previousGraphics;
        Log.logger = previousLog;
        world.close();
    }

    @Test
    @DisplayName("each player gets exactly Mindustry's snapshot once per interval, few players in the same tick")
    void sameSnapshotsInTheirOwnTick() {
        List<MockPlayer> players = addPlayers(24);
        settle();

        List<List<String>> received = new ArrayList<>();
        players.forEach(_ -> received.add(new ArrayList<>()));
        for (int tick = 0; tick < TICKS; tick++) {
            tick();
            assertThat(players.stream().filter(p -> !snapshot(p).isEmpty()).count()).isEqualTo(2);
            for (int i = 0; i < players.size(); i++) received.get(i).addAll(snapshot(players.get(i)));
            forget(players);
        }

        assertThat(received).allSatisfy(got -> assertThat(got).isEqualTo(received.getFirst()));
        sendAsMindustry();
        assertThat(received.getFirst()).hasSizeGreaterThan(3).isEqualTo(snapshot(players.getFirst()));
    }

    @Test
    @DisplayName("under fog a player gets the units and hidden ids of their own team only")
    void fogIsPerTeam() {
        Vars.state.rules.fog = true;
        List<MockPlayer> players = addPlayers(24);
        for (int i = 0; i < players.size(); i += 3) players.get(i).setTeam(Team.crux);
        settle();

        for (int tick = 0; tick < TICKS; tick++) tick();
        List<List<String>> received = players.stream().map(SpreadSyncTest::snapshot).toList();
        forget(players);
        sendAsMindustry();

        assertThat(received).isEqualTo(players.stream().map(SpreadSyncTest::snapshot).toList());
        assertThat(received.get(0)).isNotEqualTo(received.get(1));
        assertThat(received.get(0)).anyMatch(s -> s.startsWith("hidden"));
    }

    @Test
    @DisplayName("the world state goes to everyone once per interval, also while paused")
    void stateSnapshots() {
        List<MockPlayer> players = addPlayers(6);
        settle();
        Vars.state.set(GameState.State.paused);

        for (int tick = 0; tick < 5 * TICKS; tick++) tick();

        assertThat(players).allSatisfy(p -> {
            assertThat(p.sentPackets(StateSnapshotCallPacket.class)).hasSize(5).allMatch(s -> s.paused);
            assertThat(p.sentPackets(EntitySnapshotCallPacket.class)).isNotEmpty();
        });
    }

    @Test
    @DisplayName("a player who joins gets a snapshot in that very tick; one still loading the world gets none")
    void joining() {
        addPlayers(20);
        settle();

        MockPlayer joined = addPlayers(1).getFirst();
        MockPlayer loading = addPlayers(1).getFirst();
        loading.con().hasConnected = false;
        tick();

        assertThat(snapshot(joined)).isNotEmpty();
        for (int tick = 0; tick < TICKS; tick++) tick();
        assertThat(snapshot(loading)).isEmpty();
    }

    @Test
    @DisplayName("labels only one player sees are sent to that player")
    void localEntities() {
        List<MockPlayer> players = addPlayers(4);
        settle();
        for (int tick = 0; tick < TICKS; tick++) tick();
        int shared = snapshot(players.getFirst()).size();
        forget(players);

        players.get(2).con().localEntities.add(WorldLabel.create());
        for (int tick = 0; tick < TICKS; tick++) tick();

        assertThat(players).map(p -> snapshot(p).size()).containsExactly(shared, shared, shared + 1, shared);
    }

    @Test
    @DisplayName("nobody plans anything: no plan packets at all")
    void noPlansNoPackets() {
        List<MockPlayer> players = addPlayers(20);
        settle();

        for (int tick = 0; tick < 2 * PLAN_TICKS; tick++) planTick();

        assertThat(players).allSatisfy(p -> assertThat(planPackets(p)).isEmpty());
    }

    @Test
    @DisplayName("teammates see plans appear and change every round, and their end comes once and reliably")
    void plansAppearChangeAndEnd() {
        List<MockPlayer> players = addPlayers(5);
        MockPlayer enemy = players.get(4);
        enemy.setTeam(Team.crux);
        settle();
        Player builder = players.getFirst().player();

        builder.previewPlansCurrent.set(plans(80));
        planRound();
        for (MockPlayer mate : players.subList(1, 4)) {
            assertThat(planPackets(mate)).extracting(p -> p.plans.size).containsExactly(75, 5);
            assertThat(planPackets(mate)).allMatch(p -> p.player == builder && p.groupId == planPackets(mate).getFirst().groupId);
        }
        int firstGroup = planPackets(players.get(1)).getFirst().groupId;
        assertThat(reliable).isEmpty();

        forget(players);
        builder.previewPlansCurrent.set(plans(2));
        planRound();
        ClientPlanSnapshotReceivedCallPacket changed = planPackets(players.get(1)).getFirst();
        assertThat(changed.plans.size).isEqualTo(2);
        assertThat(changed.groupId).isGreaterThan(firstGroup);

        forget(players);
        builder.previewPlansCurrent.clear();
        for (int round = 0; round < 4; round++) planRound();
        for (MockPlayer mate : players.subList(1, 4)) {
            assertThat(planPackets(mate)).hasSize(1).allMatch(p -> p.plans == null && p.groupId > changed.groupId);
        }
        assertThat(reliable).hasSize(1);
        assertThat(planPackets(enemy)).isEmpty();
        assertThat(planPackets(players.getFirst())).isEmpty();
    }

    @Test
    @DisplayName("a player who left the team and comes back learns that the plans they saw are gone")
    void endOfPlansReachesReturningTeammate() {
        List<MockPlayer> players = addPlayers(3);
        MockPlayer viewer = players.get(1);
        settle();
        players.getFirst().player().previewPlansCurrent.set(plans(3));
        planRound();

        viewer.setTeam(Team.crux);
        players.getFirst().player().previewPlansCurrent.clear();
        forget(players);
        planRound();
        assertThat(planPackets(viewer)).isEmpty();

        viewer.setTeam(Team.sharded);
        planRound();
        assertThat(planPackets(viewer)).hasSize(1).allMatch(p -> p.plans == null);
    }

    @Test
    @DisplayName("plans Mindustry showed before are ended too")
    void endsPlansShownByMindustry() {
        List<MockPlayer> players = addPlayers(3);
        config.runtime.disabledFeatures.add(Feature.SPREAD_SYNC.key());
        tick();
        config.runtime.disabledFeatures.clear();

        planRound();

        assertThat(players).allSatisfy(p ->
                assertThat(planPackets(p)).hasSize(2).allMatch(packet -> packet.plans == null));
    }

    @Test
    @DisplayName("switched off at run time, Mindustry sends to everyone from the next tick")
    void canBeSwitchedOff() {
        List<MockPlayer> players = addPlayers(24);
        settle();

        config.runtime.disabledFeatures.add(Feature.SPREAD_SYNC.key());
        tick();
        assertThat(players).allMatch(p -> snapshot(p).isEmpty());
        tick();
        assertThat(players).noneMatch(p -> snapshot(p).isEmpty());

        // And on again: Mindustry's burst counts, so nobody gets a second one right after it.
        forget(players);
        config.runtime.disabledFeatures.clear();
        tick();
        assertThat(players.stream().filter(p -> !snapshot(p).isEmpty()).count()).isLessThan(3);
    }

    @Test
    @DisplayName("an error is logged once and Mindustry sends from the next tick on")
    void fallsBackOnError() throws IOException {
        List<MockPlayer> players = addPlayers(24);
        settle();
        NetServer server = spy(Vars.netServer);
        doThrow(new IllegalStateException("broken")).doCallRealMethod().when(server).writeEntitySnapshotsTeam(any(), any());
        Vars.netServer = server;

        tick();
        assertThat(players).allMatch(p -> snapshot(p).isEmpty());
        for (int i = 0; i < 3; i++) tick();

        List<List<String>> received = players.stream().map(SpreadSyncTest::snapshot).toList();
        forget(players);
        sendAsMindustry();
        assertThat(received).isEqualTo(players.stream().map(SpreadSyncTest::snapshot).toList());
        assertThat(errors).hasSize(1);
    }

    @Test
    @DisplayName("a very short interval and a server without a game are left to Mindustry")
    void leavesShortIntervalsAlone() {
        List<MockPlayer> players = addPlayers(3);
        Config.snapshotInterval.set(20);
        for (int i = 0; i < 30; i++) sync.update();
        Config.snapshotInterval.set(INTERVAL);
        Vars.state.set(GameState.State.menu);
        for (int i = 0; i < 30; i++) sync.update();

        assertThat(players).allMatch(p -> p.sentPackets().isEmpty());
        assertThat(Vars.netServer.snapshotSyncTime).isZero();
    }

    /** One tick of the server: Mindustry's part, then the plugin's. */
    private void tick() {
        tick(INTERVAL / TICKS);
    }

    private void planTick() {
        tick(500 / PLAN_TICKS + 1);
    }

    private void planRound() {
        for (int tick = 0; tick < PLAN_TICKS; tick++) planTick();
    }

    private void tick(long millis) {
        nanos += millis * 1_000_000;
        Vars.state.teams.updateTeamStats();
        Vars.netServer.update();
        sync.update();
    }

    /** Past the first round, in which everybody is new. */
    private void settle() {
        for (int tick = 0; tick < 3 * TICKS; tick++) tick();
        Groups.player.each(p -> ((MockNetConnection) p.con).clearTranscript());
        reliable.clear();
    }

    private void sendAsMindustry() {
        Vars.netServer.snapshotSyncTime = 0;
        Vars.netServer.update();
    }

    private List<MockPlayer> addPlayers(int count) {
        List<MockPlayer> players = new ArrayList<>();
        for (int i = 0; i < count; i++) players.add(world.addPlayer("p" + i, Team.sharded));
        return players;
    }

    private static void forget(List<MockPlayer> players) {
        players.forEach(p -> p.con().clearTranscript());
    }

    private static Seq<BuildPlan> plans(int count) {
        var plans = new Seq<BuildPlan>();
        for (int i = 0; i < count; i++) plans.add(new BuildPlan(i % 50, i / 50, 0, Blocks.conveyor));
        return plans;
    }

    private static List<ClientPlanSnapshotReceivedCallPacket> planPackets(MockPlayer player) {
        return player.sentPackets(ClientPlanSnapshotReceivedCallPacket.class);
    }

    private static List<String> snapshot(MockPlayer player) {
        return player.sentPackets().stream().map(packet -> switch (packet) {
            case EntitySnapshotCallPacket p -> p.amount + ":" + HexFormat.of().formatHex(p.data);
            case HiddenSnapshotCallPacket p -> "hidden:" + p.ids;
            default -> "";
        }).filter(s -> !s.isEmpty()).toList();
    }
}
