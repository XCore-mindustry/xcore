package org.xcore.plugin.sync;

import arc.Core;
import arc.Events;
import arc.math.geom.Point2;
import arc.util.Log;
import arc.util.io.Writes;
import mindustry.Vars;
import mindustry.ai.BlockIndexer;
import mindustry.content.Blocks;
import mindustry.game.EventType.WorldLoadEvent;
import mindustry.game.Team;
import mindustry.gen.BlockSnapshotCallPacket;
import mindustry.gen.Building;
import mindustry.world.Block;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.testkit.fixtures.HeadlessWorld;
import org.xcore.testkit.fixtures.MockPlayer;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

class BlockSyncTest {
    private static final long TICK = 16;
    private static final int WIDTH = 100;

    private final BlockIndexer previousIndexer = Vars.indexer;
    private final Log.LogHandler previousLog = Log.logger;
    private final BlockSync sync = new BlockSync();
    /** When each block was last sent. */
    private final Map<Integer, Long> lastSent = new HashMap<>();
    private HeadlessWorld world;
    private MockPlayer viewer;
    private long now = 1_000_000;

    @BeforeEach
    void setUp() {
        world = HeadlessWorld.create(WIDTH, WIDTH);
        Core.settings.defaults("blocksync", true);
        Vars.indexer = new BlockIndexer();
        Events.fire(new WorldLoadEvent());
        viewer = world.addPlayer("viewer", Team.sharded);
        world.addPlayer("other", Team.crux);
    }

    @AfterEach
    void tearDown() {
        world.close();
        Vars.indexer = previousIndexer;
        Log.logger = previousLog;
    }

    @Test
    @DisplayName("every synced block goes out once per cycle with Mindustry's bytes, a small part of them per tick")
    void spreadsTheBlocksOverTheCycle() throws IOException {
        build(0, 3000);
        world.setBlock(50, 90, Blocks.copperWall, Team.sharded);
        runCycle();
        Map<Integer, byte[]> stock = stockSnapshot();
        int stockPackets = viewer.sentPackets(BlockSnapshotCallPacket.class).size();
        viewer.con().clearTranscript();

        Map<Integer, Integer> times = new HashMap<>();
        int packets = 0;
        for (long t = 0; t < 10 * BlockSync.INTERVAL; t += TICK) {
            Map<Integer, byte[]> got = tick();
            packets += got.isEmpty() ? 0 : lastPackets;
            assertThat(got.size()).isLessThan(220);
            got.forEach((pos, bytes) -> {
                assertThat(bytes).isEqualTo(stock.get(pos));
                times.merge(pos, 1, Integer::sum);
            });
        }

        assertThat(times.keySet()).isEqualTo(stock.keySet()).hasSize(3000);
        assertThat(times.values()).allSatisfy(n -> assertThat(n).isBetween(9, 10));
        assertThat(packets / 10.0).as("packets per cycle").isLessThan(stockPackets * 1.25);
    }

    @Test
    @DisplayName("a small base goes out in as many packets as Mindustry needs")
    void smallBase() throws IOException {
        build(0, 100);
        stockSnapshot();
        int stockPackets = viewer.sentPackets(BlockSnapshotCallPacket.class).size();
        viewer.con().clearTranscript();

        int packets = 0;
        for (long t = 0; t < BlockSync.INTERVAL + TICK; t += TICK) if (!tick().isEmpty()) packets += lastPackets;

        assertThat(packets).isEqualTo(stockPackets);
        assertThat(lastSent).hasSize(100);
    }

    @Test
    @DisplayName("after a big base is gone, the rest is not sent in hundreds of tiny packets")
    void bigBaseIsDestroyed() throws IOException {
        build(0, 3000);
        runCycle();
        for (int i = 100; i < 3000; i++) world.setAir(i % WIDTH, i / WIDTH);
        runCycle();

        int packets = 0;
        for (long t = 0; t < BlockSync.INTERVAL; t += TICK) if (!tick().isEmpty()) packets += lastPackets;

        assertThat(packets).isBetween(3, 10);
    }

    @Test
    @DisplayName("while a big base is destroyed, no block that is left waits longer than one cycle")
    void survivorsOfABigBaseKeepTheirPace() throws IOException {
        for (int left : new int[]{10, 100, 700}) {
            build(0, 5000);
            runCycle();
            runCycle();
            // In the middle of a cycle, when a part of the survivors has been sent already.
            for (long t = 0; t < BlockSync.INTERVAL / 2; t += TICK) tick();
            for (int i = left; i < 5000; i++) world.setAir(i % WIDTH, i / WIDTH);
            lastSent.keySet().removeIf(pos -> Vars.world.build(pos) == null);
            assertThat(lastSent).hasSize(left);

            for (long t = 0; t < 4 * BlockSync.INTERVAL; t += TICK) {
                tick();
                assertThat(lastSent.values()).allMatch(at -> now - at <= BlockSync.INTERVAL + 2 * TICK);
            }
        }
    }

    @Test
    @DisplayName("while blocks are built and destroyed, none waits longer than one cycle and none is sent after its end")
    void blocksComeAndGo() throws IOException {
        var random = new Random(4);
        Map<Integer, Long> since = new HashMap<>();
        for (long t = 0; t < 12 * BlockSync.INTERVAL; t += TICK) {
            boolean growing = t < 8 * BlockSync.INTERVAL;
            for (int i = 0; i < 2; i++) {
                int x = random.nextInt(WIDTH), y = random.nextInt(WIDTH), pos = Point2.pack(x, y);
                if (growing && world.build(x, y) == null) {
                    world.setBlock(x, y, Blocks.duo, Team.sharded);
                    since.put(pos, now);
                } else if (!growing && since.size() > 2000 && since.remove(pos) != null) {
                    world.setAir(x, y);
                }
            }

            Map<Integer, byte[]> got = tick();

            assertThat(since.keySet()).containsAll(got.keySet());
            got.keySet().forEach(pos -> since.put(pos, now));
            assertThat(since.values()).allMatch(sent -> now - sent <= BlockSync.INTERVAL + 2 * TICK);
        }
        assertThat(since).hasSizeGreaterThan(1900);
    }

    @Test
    @DisplayName("a tick of many seconds sends each block once, and the cycle goes on from there")
    void survivesALongTick() throws IOException {
        build(0, 1000);
        runCycle();

        assertThat(tick(5 * BlockSync.INTERVAL)).hasSize(1000);
        assertThat(tick()).isEmpty();
        assertThat(tick()).isEmpty();
        lastSent.clear();
        runCycle();
        assertThat(lastSent).hasSize(1000);
    }

    @Test
    @DisplayName("the blocks of the last map are forgotten")
    void newMap() throws IOException {
        build(0, 1000);
        runCycle();
        Vars.world.tiles.eachTile(tile -> tile.build = null);
        Vars.world.resize(60, 60);
        Vars.world.tiles.fill();
        Events.fire(new WorldLoadEvent());
        lastSent.clear();

        world.setBlock(5, 5, Blocks.duo, Team.sharded);
        runCycle();

        assertThat(lastSent).containsOnlyKeys(Point2.pack(5, 5));
    }

    @Test
    @DisplayName("Mindustry's setting is held by its default only, so nothing is stored, and comes back")
    void neverStoresTheSetting() throws IOException {
        build(0, 10);
        tick();

        assertThat(Core.settings.getBool("blocksync")).isFalse();
        assertThat(Core.settings.has("blocksync")).isFalse();
        assertThat(Core.settings.isModified()).isFalse();

        sync.release();
        assertThat(Core.settings.getBool("blocksync")).isTrue();
    }

    @Test
    @DisplayName("an admin's own setting, on or off, is left to Mindustry, also when it is set while we send")
    void adminsSettingWins() throws IOException {
        build(0, 1000);
        runCycle();
        for (boolean own : new boolean[]{false, true}) {
            Core.settings.put("blocksync", own);
            lastSent.clear();
            runCycle();

            assertThat(lastSent).isEmpty();
            assertThat(Core.settings.getBool("blocksync")).isEqualTo(own);
        }

        Core.settings.remove("blocksync");
        runCycle();
        assertThat(lastSent).hasSize(1000);
    }

    @Test
    @DisplayName("when another plugin has switched blocks off by the default, they stay off")
    void respectsAForeignDefault() throws IOException {
        build(0, 10);
        Core.settings.defaults("blocksync", false);

        runCycle();
        sync.release();

        assertThat(lastSent).isEmpty();
        assertThat(Core.settings.getBool("blocksync")).isFalse();
    }

    @Test
    @DisplayName("when something switches Mindustry's sending on again, it is held again in the next tick")
    void holdsAgain() throws IOException {
        tick();
        Core.settings.defaults("blocksync", true);
        tick();

        assertThat(Core.settings.getBool("blocksync")).isFalse();
    }

    private void build(int from, int to) {
        Block[] blocks = {Blocks.duo, Blocks.combustionGenerator, Blocks.graphitePress};
        for (int i = from; i < to; i++) {
            Block block = blocks[i % 2];
            world.setBlock(i % WIDTH, i / WIDTH, block, i % 5 == 0 ? Team.crux : Team.sharded);
        }
    }

    private void runCycle() throws IOException {
        for (long t = 0; t <= BlockSync.INTERVAL; t += TICK) tick();
    }

    private Map<Integer, byte[]> tick() throws IOException {
        return tick(TICK);
    }

    private int lastPackets;

    /** One tick; returns what the viewer got, by position. */
    private Map<Integer, byte[]> tick(long millis) throws IOException {
        now += millis;
        Vars.state.teams.updateTeamStats();
        sync.update(now);
        Map<Integer, byte[]> got = received();
        got.keySet().forEach(pos -> lastSent.put(pos, now));
        return got;
    }

    private Map<Integer, byte[]> stockSnapshot() throws IOException {
        Vars.state.teams.updateTeamStats();
        viewer.con().clearTranscript();
        Vars.netServer.writeBlockSnapshots();
        List<BlockSnapshotCallPacket> packets = viewer.sentPackets(BlockSnapshotCallPacket.class);
        return decode(packets);
    }

    private Map<Integer, byte[]> received() throws IOException {
        List<BlockSnapshotCallPacket> packets = viewer.sentPackets(BlockSnapshotCallPacket.class);
        lastPackets = packets.size();
        Map<Integer, byte[]> got = decode(packets);
        if (lastPackets > 0) viewer.con().clearTranscript();
        return got;
    }

    /** Fails when a packet is not what a client can read, or holds a block twice. */
    private static Map<Integer, byte[]> decode(List<BlockSnapshotCallPacket> packets) throws IOException {
        Map<Integer, byte[]> states = new HashMap<>();
        for (BlockSnapshotCallPacket packet : packets) {
            ByteBuffer data = ByteBuffer.wrap(packet.data);
            assertThat(packet.data.length).isLessThan(1100);
            for (int i = 0; i < packet.amount; i++) {
                int pos = data.getInt();
                Building build = Vars.world.build(pos);
                assertThat(build).isNotNull();
                assertThat(data.getShort()).isEqualTo(build.block.id);
                byte[] state = new byte[stateOf(build).length];
                data.get(state);
                assertThat(states.put(pos, state)).isNull();
            }
            assertThat(data.hasRemaining()).isFalse();
        }
        return states;
    }

    private static byte[] stateOf(Building build) throws IOException {
        var bytes = new ByteArrayOutputStream();
        build.writeSync(new Writes(new DataOutputStream(bytes)));
        return bytes.toByteArray();
    }
}
