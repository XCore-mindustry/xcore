package org.xcore.plugin.sync;

import arc.struct.Seq;
import arc.util.Reflect;
import arc.util.Time;
import arc.util.Timekeeper;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.core.NetServer;
import mindustry.entities.units.BuildPlan;
import mindustry.game.Team;
import mindustry.gen.ClientPlanSnapshotReceivedCallPacket;
import mindustry.gen.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.testkit.fixtures.HeadlessWorld;
import org.xcore.testkit.fixtures.MockPlayer;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PlanSyncTest {
    private static final int TICKS = 25;

    private final List<MockPlayer> players = new ArrayList<>();
    /** Whose plans each player got and how many per packet, read at once: Mindustry reuses its list of plans. */
    private final List<List<String>> received = new ArrayList<>();
    private HeadlessWorld world;
    private PlanSync sync;
    private long now = 1_000_000;

    @BeforeEach
    void setUp() {
        world = HeadlessWorld.create(50, 50);
        for (int i = 0; i < 24; i++) players.add(world.addPlayer("p" + i, i < 20 ? Team.sharded : Team.crux));
        Vars.state.teams.updateTeamStats();
        for (MockPlayer player : players) {
            var plans = new ArrayList<String>();
            received.add(plans);
            player.con().onSend(packet -> {
                if (packet instanceof ClientPlanSnapshotReceivedCallPacket p) {
                    plans.add(p.player.plainName() + ":" + (p.plans == null ? "none" : p.plans.size));
                }
            });
        }
        plan(0, 80);
        plan(1, 75);
        plan(2, 3);
        plan(21, 5);
        sync = new PlanSync();
        for (int i = 0; i < 3; i++) round();
        forget();
    }

    @AfterEach
    void tearDown() {
        world.close();
    }

    @Test
    @DisplayName("each player gets Mindustry's packets of every teammate once per round, a small part of them per tick")
    void samePacketsSpread() {
        for (int tick = 0; tick < TICKS; tick++) {
            int before = received();
            tick();
            assertThat(received() - before).isLessThanOrEqualTo(2 * PlayerRotation.GROUP * 20);
        }
        List<List<String>> ours = sorted();
        forget();
        sendAsMindustry();

        assertThat(ours).isEqualTo(sorted());
        assertThat(ours.get(3)).hasSize(20).contains("p0:75", "p0:5", "p1:75", "p2:3", "p4:none");
        assertThat(ours.get(20)).containsExactly("p21:5", "p22:none", "p23:none");
    }

    @Test
    @DisplayName("a newer round has a higher number, so a client drops the packets of an older one")
    void roundsAreNumbered() {
        round();
        int first = groupOf(players.get(3), players.get(0).player());
        forget();
        round();

        assertThat(groupOf(players.get(3), players.get(0).player())).isEqualTo(first + 1);
    }

    @Test
    @DisplayName("Mindustry sends no plans while this works, and does again when it stops")
    void holdsMindustry() {
        makeMindustryDue();
        tick();
        forget();
        Vars.netServer.update();
        assertThat(received()).isZero();

        sendAsMindustry();
        assertThat(received()).isPositive();
    }

    private void tick() {
        now += PlanSync.INTERVAL / TICKS;
        sync.update(now, players.stream().map(MockPlayer::player).toList());
    }

    private void round() {
        for (int tick = 0; tick < TICKS; tick++) tick();
    }

    private static void sendAsMindustry() {
        makeMindustryDue();
        Vars.netServer.update();
    }

    /** Turns Mindustry's own clock for plans, and stops the one for units. */
    private static void makeMindustryDue() {
        Reflect.set(Reflect.<Timekeeper>get(NetServer.class, "planPreviewSyncTime"), "lastTime", 0L);
        Vars.netServer.snapshotSyncTime = Time.millis();
    }

    private void plan(int player, int count) {
        var plans = new Seq<BuildPlan>();
        for (int i = 0; i < count; i++) plans.add(new BuildPlan(i % 50, i / 50, 0, Blocks.conveyor));
        players.get(player).player().previewPlansCurrent.set(plans);
    }

    private int received() {
        return received.stream().mapToInt(List::size).sum();
    }

    private void forget() {
        players.forEach(p -> p.con().clearTranscript());
        received.forEach(List::clear);
    }

    private static int groupOf(MockPlayer viewer, Player planner) {
        return viewer.sentPackets(ClientPlanSnapshotReceivedCallPacket.class).stream()
                .filter(p -> p.player == planner).findFirst().orElseThrow().groupId;
    }

    private List<List<String>> sorted() {
        return received.stream().map(plans -> plans.stream().sorted().toList()).toList();
    }
}
