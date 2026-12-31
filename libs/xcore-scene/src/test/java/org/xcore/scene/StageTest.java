package org.xcore.scene;

import arc.Events;
import arc.files.Fi;
import arc.graphics.Pixmap;
import arc.graphics.PixmapIO;
import arc.struct.Seq;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.content.UnitTypes;
import mindustry.core.NetServer;
import mindustry.ctype.ContentType;
import mindustry.game.EventType.PlayerJoin;
import mindustry.game.EventType.PlayerLeave;
import mindustry.game.EventType.TapEvent;
import mindustry.game.EventType.WorldLoadBeginEvent;
import mindustry.game.Team;
import mindustry.gen.RemoveMarkerCallPacket;
import mindustry.gen.SyncVariableCallPacket;
import mindustry.mod.DataAssetCache;
import mindustry.mod.data.ContentAsset;
import mindustry.type.Item;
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

    /** What the game does when a scene with pictures is in the next world: the player loads it as a new one. */
    private Stage nextWorld(MockPlayer player) {
        player.player().remove();
        Stage stage = Stage.install(scene, 40, 30);
        player.con().hasConnected = false;
        player.con().clearTranscript();
        return stage;
    }

    @Test
    void whoCameFromTheWorldBeforeDoesNotJoinAgain(HeadlessWorld world) {
        MockPlayer player = world.join("p", Team.sharded);
        Events.on(PlayerJoin.class, event -> seen.add("join"));
        Stage stage = nextWorld(player);

        stage.set(online, 7);
        assertThat(synced(player)).isEmpty();
        NetServer.connectConfirm(player.player());

        assertThat(synced(player)).containsExactlyInAnyOrder(7.0, "none");
        assertThat(player.con().hasConnected).isTrue();
        assertThat(seen).isEmpty();
        world.join("new", Team.sharded);
        assertThat(seen).containsExactly("join");
    }

    @Test
    void whoQuitsWhileLoadingTheNextWorldLeaves(HeadlessWorld world) {
        MockPlayer loading = world.join("loading", Team.sharded), playing = world.join("playing", Team.sharded);
        Events.on(PlayerLeave.class, event -> seen.add(event.player.name));
        nextWorld(loading);

        world.leave(loading);
        world.leave(playing);
        timer.advance(1);

        assertThat(seen).containsExactlyInAnyOrder("loading", "playing");
    }

    @Test
    void closingTheStageDoesNotForgetWhoIsLoading(HeadlessWorld world) {
        MockPlayer stays = world.join("stays", Team.sharded), quits = world.join("quits", Team.sharded);
        Events.on(PlayerJoin.class, event -> seen.add("join"));
        Events.on(PlayerLeave.class, event -> seen.add(event.player.name));
        quits.player().remove();
        Stage stage = nextWorld(stays);
        quits.con().hasConnected = false;

        stage.close();
        NetServer.connectConfirm(stays.player());
        world.leave(quits);
        timer.advance(1);

        assertThat(seen).containsExactly("quits");
        assertThat(timer.pending()).isZero();
        assertThat(stays.sentPackets(RemoveMarkerCallPacket.class)).as("the world they loaded still had it").hasSize(1);
    }

    @Test
    void twoStagesInOneWorldReportALeaveOnce(HeadlessWorld world) {
        MockPlayer player = world.join("p", Team.sharded);
        Events.on(PlayerLeave.class, event -> seen.add("leave"));
        player.player().remove();
        Stage.install(scene, 40, 30).close();
        nextWorld(player);

        world.leave(player);
        timer.advance(1);

        assertThat(seen).containsExactly("leave");
    }

    @Test
    void aNewStageKeepsItsMarkersFromTheOneBefore(HeadlessWorld world) {
        MockPlayer player = world.join("p", Team.sharded);
        player.player().remove();
        Stage.install(scene, 40, 30).close();
        nextWorld(player);

        NetServer.connectConfirm(player.player());

        assertThat(player.sentPackets(RemoveMarkerCallPacket.class)).isEmpty();
    }

    @Test
    void aHandlerThatClosesTheStageIsTheLastOne(HeadlessWorld world) {
        Stage[] stage = new Stage[1];
        scene.root().group().hotspot(5).onEnter(player -> stage[0].close());
        scene.root().group().hotspot(5).onEnter(player -> seen.add("in"));
        MockPlayer player = world.join("p", Team.sharded);
        player.spawnUnit(UnitTypes.alpha);
        player.setTile(40, 30);
        stage[0] = Stage.install(scene, 40, 30);

        timer.advance(0.3f);

        assertThat(seen).isEmpty();
    }

    @Test
    void endingTheStageSparesTheOtherListeners(HeadlessWorld world) {
        var mainLoop = world.mainLoop();
        Stage.install(scene, 40, 30);
        Events.on(WorldLoadBeginEvent.class, event -> seen.add("other"));

        Events.fire(new WorldLoadBeginEvent());
        mainLoop.runUntilIdle();
        Events.fire(new WorldLoadBeginEvent());

        assertThat(seen).containsExactly("other", "other");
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

        Events.fire(new TapEvent(player.player(), world.tile(50, 30)));
        assertThat(seen).hasSize(2);
        Events.fire(new TapEvent(player.player(), world.tile(41, 40)));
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
        Events.fire(new TapEvent(world.join("p", Team.sharded).player(), world.tile(40, 30)));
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
        Events.fire(new WorldLoadBeginEvent());

        assertThat(synced(world.join("p", Team.sharded))).isEmpty();
        assertThat(timer.pending()).isZero();
    }

    @Test
    void replacesTheSceneThatCameWithASave(HeadlessWorld world) {
        world.setBlock(1, 0, Blocks.worldProcessor, Team.sharded); // the map's own
        Stage.install(scene, 40, 30);
        Events.fire(new WorldLoadBeginEvent()); // as if the world was saved and loaded again

        Stage.install(scene, 40, 30);

        assertThat(Vars.state.markers.size()).isEqualTo(1);
        assertThat(world.tile(0, 0).block()).isEqualTo(Blocks.worldProcessor);
        assertThat(world.tile(1, 0).block()).isEqualTo(Blocks.worldProcessor);
        assertThat(world.tile(2, 0).block()).isEqualTo(Blocks.air);
    }

    @Test
    void aSavedSceneRemembersTheWallUnderIt(HeadlessWorld world) {
        world.tile(0, 0).setBlock(Blocks.snowWall);
        Stage.install(scene, 40, 30);
        Events.fire(new WorldLoadBeginEvent());

        Stage.install(scene, 40, 30).close();

        assertThat(world.tile(0, 0).block()).isEqualTo(Blocks.snowWall);
    }

    @Test
    void aWorldWithoutRoomKeepsTheSceneItHas(HeadlessWorld world) {
        Stage.install(scene, 40, 30);
        Events.fire(new WorldLoadBeginEvent());
        for (int i = 1; i < world.width() * world.height(); i++) {
            world.setBlock(i % world.width(), i / world.width(), Blocks.copperWall, Team.sharded);
        }
        Scene larger = new Scene();
        Signal.Num signal = larger.number("signal", 0);
        for (int i = 0; i < 200; i++) larger.root().label(signal, " ", i + "");

        assertThatThrownBy(() -> Stage.install(larger, 40, 30)).hasMessageContaining("No room");

        assertThat(world.tile(0, 0).block()).isEqualTo(Blocks.worldProcessor);
        assertThat(Vars.state.markers.size()).isEqualTo(1);
    }

    @Test
    void picturesBecomeAssetsOfTheWorld(@TempDir Path cache) throws Exception {
        ContentAsset ore = new ContentAsset("ore.json", ContentType.item, "{}");
        Vars.state.data.load(Seq.with(ore));
        Item placed = Vars.content.items().peek();
        assertThat(placed.name).endsWith("ore");
        Vars.assetCacheDirectory = new Fi(cache.toFile());
        Vars.assetCache = new DataAssetCache();
        Image image = Image.png("dot", PixmapIO.writePngBytes(new Pixmap(4, 2)));
        scene.root().sprite(image);
        scene.root().sprite(image);

        Stage stage = Stage.install(scene, 40, 30);

        assertThat(Vars.content.items().peek()).as("the map's own content stays").isSameAs(placed);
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
