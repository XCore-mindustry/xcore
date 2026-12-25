package org.xcore.plugin.map;

import arc.files.Fi;
import arc.struct.StringMap;
import arc.util.Time;
import arc.util.io.Streams;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.content.Items;
import mindustry.content.UnitTypes;
import mindustry.core.Logic;
import mindustry.core.NetClient;
import mindustry.core.NetServer;
import mindustry.game.FogControl;
import mindustry.game.MapObjectives.TextMarker;
import mindustry.game.Team;
import mindustry.game.Teams.BlockPlan;
import mindustry.gen.Groups;
import mindustry.gen.Player;
import mindustry.gen.WorldDataBeginCallPacket;
import mindustry.io.SaveFileReader.CustomChunk;
import mindustry.io.SaveVersion;
import mindustry.maps.Map;
import mindustry.net.NetworkIO;
import mindustry.net.Packets.StreamBegin;
import mindustry.net.WorldReloader;
import mindustry.world.Block;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.testkit.fixtures.HeadlessWorld;
import org.xcore.testkit.fixtures.MockPlayer;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.InflaterInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class SharedWorldReloaderTest {
    private static final int SIZE = 60;

    private final Logic previousLogic = Vars.logic;
    private final FogControl previousFog = Vars.fogControl;
    private final Fi previousMaps = Vars.customMapDirectory;
    private final Probe probe = new Probe();
    private HeadlessWorld world;

    @BeforeEach
    void setUp() {
        world = HeadlessWorld.create(SIZE, SIZE);
        Vars.logic = mock(Logic.class);
        Vars.fogControl = mock(FogControl.class); // no team sees another's units
        Vars.customMapDirectory = new Fi("maps");
        Vars.state.map = new Map(new Fi("test.msav"), SIZE, SIZE, StringMap.of("name", "Test"), true);
        SaveVersion.addCustomChunk("xcore-test-probe", probe);
    }

    @AfterEach
    void tearDown() {
        probe.enabled = false;
        Vars.logic = previousLogic;
        Vars.fogControl = previousFog;
        Vars.customMapDirectory = previousMaps;
        world.close();
    }

    @Test
    @DisplayName("each player gets byte for byte the world Mindustry writes for them")
    void sameWorldAsMindustry() throws IOException {
        fillWorld();
        List<MockPlayer> players = addPlayers(12);

        reload(new SharedWorldReloader());

        for (MockPlayer player : players) assertThat(received(player)).isEqualTo(stock(player.player()));
        assertThat(new HashSet<>(players.stream().map(p -> p.player().id).toList())).hasSize(12);
    }

    @Test
    @DisplayName("the world is written twice however many players there are, not once per player")
    void writesTheWorldOnce() {
        addPlayers(12);

        reload(new WorldReloader());
        assertThat(probe.writes).isEqualTo(12);

        probe.writes = 0;
        reload(new SharedWorldReloader());
        assertThat(probe.writes).isEqualTo(2);
    }

    @Test
    @DisplayName("players see the same packets, teams and admin rights as with Mindustry's reloader")
    void sameEffectsAsMindustry() {
        List<MockPlayer> players = addPlayers(6);
        Vars.state.rules.pvp = true;
        // Counts the line-up the way MiniPvP does, so the order of the calls shows in the teams.
        Vars.netServer.assigner = (player, all) -> {
            int blue = 0;
            for (Player other : all) if (other != player && other.team() == Team.blue) blue++;
            return blue < 3 ? Team.blue : Team.crux;
        };

        reload(new WorldReloader());
        List<String> expected = players.stream().map(SharedWorldReloaderTest::effects).toList();
        players.forEach(p -> {
            p.con().clearTranscript();
            p.setTeam(Team.sharded);
        });
        reload(new SharedWorldReloader());

        assertThat(players.stream().map(SharedWorldReloaderTest::effects)).isEqualTo(expected);
        assertThat(expected.getFirst()).contains("blue").contains("admin=true")
                .contains(WorldDataBeginCallPacket.class.getSimpleName()).contains(StreamBegin.class.getSimpleName());
    }

    @Test
    @DisplayName("under fog each team gets only the units it can see")
    void fogIsPerTeam() throws IOException {
        fillWorld();
        Vars.state.rules.fog = true;
        Vars.state.rules.pvp = true;
        List<MockPlayer> players = addPlayers(6);
        Vars.netServer.assigner = (player, all) -> player.name.length() % 2 == 0 ? Team.sharded : Team.crux;

        reload(new SharedWorldReloader());

        for (MockPlayer player : players) assertThat(received(player)).isEqualTo(stock(player.player()));
        assertThat(probe.writes - players.size()).as("two per team; the rest are this test's own").isEqualTo(4);
    }

    @Test
    @DisplayName("a world that is not the same twice is packed for each player by Mindustry")
    void fallsBackWhenWorldsDiffer() throws IOException {
        List<MockPlayer> players = addPlayers(5);
        probe.changing = true;

        reload(new SharedWorldReloader());

        Set<Integer> seen = new HashSet<>();
        for (MockPlayer player : players) {
            byte[] world = received(player);
            seen.add((int) world[world.length - 1]);
        }
        assertThat(seen).as("every player has a world written for them alone").hasSize(5);
    }

    @Test
    @DisplayName("a failure while sharing leaves the players with Mindustry's own worlds")
    void fallsBackOnError() throws IOException {
        List<MockPlayer> players = addPlayers(3);
        probe.failures = 1;

        reload(new SharedWorldReloader());

        for (MockPlayer player : players) assertThat(received(player)).isEqualTo(stock(player.player()));
    }

    @Test
    @DisplayName("one player, a player without a connection and an empty server are handled as before")
    void fewPlayers() throws IOException {
        reload(new SharedWorldReloader());

        MockPlayer only = addPlayers(1).getFirst();
        reload(new SharedWorldReloader());
        assertThat(received(only)).isEqualTo(stock(only.player()));

        List<MockPlayer> more = addPlayers(3);
        only.con().clearTranscript();
        var reloader = new SharedWorldReloader();
        reloader.begin();
        more.getFirst().player().con = null;
        reloader.end();
        assertThat(more.getFirst().con().receivedStreams()).isEmpty();
        assertThat(received(only)).isEqualTo(stock(only.player()));
    }

    @Test
    @DisplayName("with external assets Mindustry asks each client for them first")
    void externalAssets() {
        List<MockPlayer> players = addPlayers(3);
        Vars.state.data = spy(Vars.state.data);
        doReturn(true).when(Vars.state.data).hasExternalAssets();
        NetServer server = spy(Vars.netServer);
        doNothing().when(server).sendWorldAndAssets(any());
        Vars.netServer = server;

        reload(new SharedWorldReloader());

        verify(server, times(3)).sendWorldAndAssets(any());
        assertThat(players).allSatisfy(p -> assertThat(p.con().receivedStreams()).isEmpty());
    }

    @Test
    @DisplayName("Mindustry's client loads the world it receives")
    void clientLoadsTheWorld() throws IOException {
        fillWorld();
        List<MockPlayer> players = addPlayers(3);
        reload(new SharedWorldReloader());
        MockPlayer receiver = players.get(1);
        byte[] packed = receiver.con().receivedStreams().values().iterator().next();
        int id = receiver.id();

        Vars.netClient = mock(NetClient.class);
        Vars.player = Player.create();
        try {
            Vars.world.resize(1, 1);
            Groups.clear();
            Time.clear();
            NetworkIO.loadWorld(new InflaterInputStream(new ByteArrayInputStream(packed)));

            assertThat(Vars.player.id).isEqualTo(id);
            assertThat(Vars.player.name).isEqualTo(receiver.name());
            assertThat(Vars.world.width()).isEqualTo(SIZE);
            assertThat(Vars.world.tile(30, 30).build.items.get(Items.copper)).isEqualTo(321);
            assertThat(Vars.world.tile(12, 5).block()).isEqualTo(Blocks.conveyor);
            assertThat(Groups.unit.size()).isEqualTo(2);
            assertThat(Vars.state.markers.has(7)).isTrue();
            assertThat(Vars.state.rules.objectiveFlags.contains("shared")).isTrue();
        } finally {
            Vars.netClient = null;
        }
    }

    /** Terrain, buildings with state, units of two teams, ruined blocks to rebuild, a marker and rules. */
    private void fillWorld() {
        Vars.world.setGenerating(true);
        Block[] floors = {Blocks.stone, Blocks.sand, Blocks.grass, Blocks.darksand};
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                world.setFloor(x, y, floors[(x / 7 + y / 5) % floors.length]);
                if ((x * 31 + y * 17) % 23 == 0) world.tile(x, y).setOverlay(Blocks.oreCopper);
            }
        }
        Vars.world.setGenerating(false);
        world.addCore(Team.sharded, 30, 30).items.set(Items.copper, 321);
        world.addCore(Team.crux, 50, 50).items.set(Items.lead, 7);
        for (int x = 10; x < 20; x++) world.setBlock(x, 5, Blocks.conveyor, Team.sharded, x % 4);
        world.setBlock(20, 20, Blocks.router, Team.crux);
        world.build(20, 20).health = 3f;
        Vars.state.rules.unitCap = 10;
        world.spawnUnit(UnitTypes.dagger, Team.sharded, 320, 320);
        world.spawnUnit(UnitTypes.flare, Team.crux, 400, 400);
        Team.sharded.data().plans.addLast(new BlockPlan(3, 4, (short) 1, Blocks.conveyor, null));
        Vars.state.rules.objectiveFlags.add("shared");
        Vars.state.markers.add(7, new TextMarker());
        Vars.state.wave = 9;
        Vars.state.tick = 12.5;
    }

    private List<MockPlayer> addPlayers(int count) {
        List<MockPlayer> players = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            String name = "Игрок " + "x".repeat(i) + i;
            boolean admin = i % 3 == 0;
            players.add(world.addPlayer(b -> b.name(name).uuid("uuid-" + name).admin(admin)));
        }
        return players;
    }

    private static void reload(WorldReloader reloader) {
        reloader.begin();
        reloader.end();
    }

    private static String effects(MockPlayer player) {
        return player.team() + " admin=" + player.isAdmin() + " at " + player.x() + "," + player.y() + " "
                + player.sentPackets().stream().map(p -> p.getClass().getSimpleName()).distinct().toList();
    }

    private static byte[] received(MockPlayer player) throws IOException {
        var streams = player.con().receivedStreams().values();
        assertThat(streams).hasSize(1);
        // Checks the zlib checksum too.
        return Streams.copyBytes(new InflaterInputStream(new ByteArrayInputStream(streams.iterator().next())));
    }

    private static byte[] stock(Player player) {
        var out = new ByteArrayOutputStream();
        NetworkIO.writeWorld(player, out);
        return out.toByteArray();
    }

    /** The last thing in every world: counts how often one is written, and can make two differ or fail. */
    private static final class Probe implements CustomChunk {
        private boolean enabled = true;
        private boolean changing;
        private int failures;
        private int writes;

        @Override
        public void write(DataOutput stream) throws IOException {
            writes++;
            if (failures-- > 0) throw new IllegalStateException("world cannot be written");
            stream.writeInt(changing ? writes : 1);
        }

        @Override
        public void read(DataInput stream) throws IOException {
            stream.readInt();
        }

        @Override
        public boolean shouldWrite() {
            return enabled;
        }
    }
}
