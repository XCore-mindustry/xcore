package org.xcore.scene;

import arc.files.Fi;
import arc.graphics.Pixmap;
import arc.graphics.PixmapIO;
import arc.struct.Seq;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.content.UnitTypes;
import mindustry.game.EventType.TapEvent;
import mindustry.game.EventType.WorldLoadBeginEvent;
import mindustry.game.Team;
import mindustry.gen.SyncVariableCallPacket;
import mindustry.mod.DataAssetCache;
import mindustry.world.blocks.logic.LogicBlock.LogicBuild;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.xcore.testkit.fixtures.HeadlessWorld;
import org.xcore.testkit.fixtures.ManualTimer;
import org.xcore.testkit.fixtures.MockPlayer;
import org.xcore.testkit.fixtures.junit.WithHeadlessWorld;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@WithHeadlessWorld(width = 80, height = 60)
class StageTest {
    private final Scene scene = new Scene();
    private final Signal.Num online = scene.number("online", 0);
    private final Signal.Text map = scene.text("map", "none");
    private final List<String> seen = new ArrayList<>();
    private ManualTimer timer;

    @BeforeEach
    void setUp(HeadlessWorld world) {
        timer = world.timer();
        new SceneFixture(new Scene()); // the game's logic variables
        scene.root().label(map, online);
    }

    private static List<Object> synced(MockPlayer player) {
        return player.sentPackets(SyncVariableCallPacket.class).stream().map(packet -> packet.value).toList();
    }

    @Test
    void aChangeReachesPlayersOnceAndLateOnesToo(HeadlessWorld world) {
        Stage stage = Stage.install(scene, 40, 30);
        MockPlayer first = world.join("first", Team.sharded);
        first.con().clearTranscript();

        stage.set(online, 5);
        stage.set(online, 5);
        assertThat(synced(first)).containsExactly(5.0);

        MockPlayer second = world.join("second", Team.sharded);
        assertThat(synced(second)).containsExactlyInAnyOrder(5.0, "none");
        assertThat(stage.get(online)).isEqualTo(5);
    }

    @Test
    void theWorldSentToNewPlayersHoldsTheCurrentValues() {
        Stage stage = Stage.install(scene, 40, 30);
        stage.set(map, "Glacier");

        LogicBuild build = (LogicBuild) Vars.world.tile(0, 0).build;
        assertThat(build.block).isEqualTo(Blocks.worldProcessor);
        assertThat(build.executor.optionalVar("s1").objval).isEqualTo("Glacier");
    }

    @Test
    void onePlayersOwnValueStaysTheirs(HeadlessWorld world) {
        Stage stage = Stage.install(scene, 40, 30);
        MockPlayer alice = world.join("alice", Team.sharded), bob = world.join("bob", Team.sharded);
        alice.con().clearTranscript();
        bob.con().clearTranscript();

        stage.set(alice.player(), online, 1);
        stage.set(online, 9);

        assertThat(synced(alice)).containsExactly(1.0);
        assertThat(synced(bob)).containsExactly(9.0);
    }

    @Test
    void aHotspotFollowsItsGroup(HeadlessWorld world) {
        Vars.state.tick = 0;
        scene.root().group().orbit(10, Expr.spin(4)).hotspot(2)
                .onEnter(player -> seen.add("in")).onLeave(player -> seen.add("out")).onTap(player -> seen.add("tap"));
        Stage.install(scene, 40, 30);
        MockPlayer player = world.join("p", Team.sharded);
        player.spawnUnit(UnitTypes.alpha);
        player.setTile(50, 30);

        timer.advance(0.3f);
        assertThat(seen).containsExactly("in");
        Vars.state.tick = 60; // a quarter turn later it is above the origin
        timer.advance(0.1f);
        assertThat(seen).containsExactly("in", "out");

        arc.Events.fire(new TapEvent(player.player(), world.tile(50, 30)));
        assertThat(seen).hasSize(2);
        arc.Events.fire(new TapEvent(player.player(), world.tile(41, 40)));
        assertThat(seen).last().isEqualTo("tap");
    }

    @Test
    void closingLeavesTheWorldAsItWas(HeadlessWorld world) {
        scene.root().group().at(0, 0).hotspot(5).onTap(player -> seen.add("tap"));
        Stage stage = Stage.install(scene, 40, 30);
        assertThat(Vars.state.markers.size()).isEqualTo(1);

        stage.close();
        stage.close();

        assertThat(Vars.state.markers.size()).isZero();
        assertThat(world.tile(0, 0).block()).isEqualTo(Blocks.air);
        arc.Events.fire(new TapEvent(world.join("p", Team.sharded).player(), world.tile(40, 30)));
        assertThat(seen).isEmpty();
    }

    @Test
    void aWallGivesWayToTheProcessorsAndComesBack(HeadlessWorld world) {
        world.tile(0, 0).setBlock(Blocks.snowWall);
        Stage stage = Stage.install(scene, 40, 30);
        assertThat(world.tile(0, 0).block()).isEqualTo(Blocks.worldProcessor);

        stage.close();

        assertThat(world.tile(0, 0).block()).isEqualTo(Blocks.snowWall);
    }

    @Test
    void anotherWorldEndsTheStage(HeadlessWorld world) {
        Stage.install(scene, 40, 30);
        arc.Events.fire(new WorldLoadBeginEvent());

        assertThat(synced(world.join("p", Team.sharded))).isEmpty();
        assertThat(timer.pending()).isZero();
    }

    @Test
    void replacesTheSceneThatCameWithASave(HeadlessWorld world) {
        world.setBlock(1, 0, Blocks.worldProcessor, Team.sharded); // the map's own
        Stage.install(scene, 40, 30);
        arc.Events.fire(new WorldLoadBeginEvent()); // as if the world was saved and loaded again

        Stage.install(scene, 40, 30);

        assertThat(Vars.state.markers.size()).isEqualTo(1);
        assertThat(world.tile(0, 0).block()).isEqualTo(Blocks.worldProcessor);
        assertThat(world.tile(1, 0).block()).isEqualTo(Blocks.worldProcessor);
        assertThat(world.tile(2, 0).block()).isEqualTo(Blocks.air);
    }

    @Test
    void picturesBecomeAssetsOfTheWorld(@TempDir Path cache) throws Exception {
        Vars.assetCacheDirectory = new Fi(cache.toFile());
        Vars.assetCache = new DataAssetCache();
        Image image = Image.png("dot", PixmapIO.writePngBytes(new Pixmap(4, 2)));
        scene.root().sprite(image);
        scene.root().sprite(image);

        Stage stage = Stage.install(scene, 40, 30);

        assertThat(Vars.state.data.getImages().size).isEqualTo(1);
        assertThat(Vars.state.data.getImages().first().isCached()).isTrue();
        assertThat("dp-" + Vars.state.data.getImages().first().name).isEqualTo(image.region());
        assertThat(Vars.state.data.getAllExternalAssets().size).isEqualTo(1);

        Vars.state.data.load(new Seq<>()); // someone else's assets
        stage.restoreImages();
        assertThat(Vars.state.data.getImages().size).isEqualTo(1);
    }

    @Test
    void needsWorldProcessors() {
        Vars.state.rules.disableWorldProcessors = true;
        assertThatThrownBy(() -> Stage.install(scene, 40, 30)).hasMessageContaining("world processors off");
    }
}
