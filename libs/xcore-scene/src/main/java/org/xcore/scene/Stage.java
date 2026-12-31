package org.xcore.scene;

import arc.Core;
import arc.Events;
import arc.func.Cons;
import arc.struct.Seq;
import arc.util.Timer;
import mindustry.content.Blocks;
import mindustry.game.EventType.PlayerConnectionConfirmed;
import mindustry.game.EventType.PlayerLeave;
import mindustry.game.EventType.TapEvent;
import mindustry.game.EventType.WorldLoadBeginEvent;
import mindustry.gen.Groups;
import mindustry.gen.Player;
import mindustry.gen.RemoveMarkerCallPacket;
import mindustry.gen.SyncVariableCallPacket;
import mindustry.logic.LVar;
import mindustry.mod.data.ImageAsset;
import mindustry.net.NetConnection;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.blocks.logic.LogicBlock.LogicBuild;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static mindustry.Vars.net;
import static mindustry.Vars.state;
import static mindustry.Vars.tilesize;
import static mindustry.Vars.world;

/**
 * A {@link Scene} in the running world: the handle for changing its signals and taking it down.
 *
 * <p>The scene is part of the world, so it must be installed after the world has loaded and before
 * players receive it: in a {@code WorldLoadEvent} handler. Clients then get everything with the
 * world itself. A stage ends by itself when another world loads. Main thread only.
 */
public final class Stage implements AutoCloseable {
    /** High enough not to meet the ids a map's own processors give their markers. */
    private static final int FIRST_ID = 0x5ce7e000;
    /** Marks the scene's processors, so they are told from the map's own. */
    private static final String TAG = "xcore-scene";
    private static final float WATCH_SECONDS = 0.1f;

    /** Where a signal lives: a variable of a processor. */
    private record Slot(LogicBuild build, LVar variable) {}

    private record Area(Hotspot hotspot, Transform at) {}

    /** A tile a processor took, and the wall that stood there. */
    private record Place(Tile tile, Block before) {}

    private final Scene scene;
    private final int originX, originY;
    private final List<Place> processors = new ArrayList<>();
    private final Set<Image.Png> images;
    private final Map<Signal, List<Slot>> slots = new HashMap<>();
    private final Map<Signal, Object> values = new HashMap<>();
    /** What {@link #set(Player, Signal.Num, double)} gave to one player only. */
    private final Map<Player, Map<Signal, Object>> own = new HashMap<>();
    private final Map<Player, Set<Hotspot>> inside = new HashMap<>();
    private final List<Area> areas = new ArrayList<>();
    private final Set<Integer> markers;
    private final Timer.Task watch;
    private final List<Runnable> listeners = new ArrayList<>();
    /** Who was on the server before this world, and has not opened it yet. */
    private final Set<NetConnection> returning = new HashSet<>();

    private Stage(Scene scene, int originX, int originY) {
        this.scene = scene;
        this.originX = originX;
        this.originY = originY;
        var compiled = SceneCompiler.compile(scene, originX, originY, FIRST_ID);
        if (state.rules.disableWorldProcessors) {
            throw new IllegalStateException("The map's rules turn world processors off, and a scene is played by them");
        }
        removeSaved();

        // Taken first: a world without room for the processors is left as it was.
        List<Tile> room = room(compiled.programs().size());
        images = compiled.images();
        restoreImages();
        markers = compiled.markers().keySet();
        compiled.markers().forEach(state.markers::add);
        scene.signals.values().forEach(signal -> values.put(signal, signal.initial()));
        for (int i = 0; i < room.size(); i++) place(room.get(i), compiled.programs().get(i));
        for (Hotspot hotspot : scene.hotspots()) areas.add(new Area(hotspot, Transform.of(scene, hotspot.group)));

        for (NetConnection connection : net.getConnections()) {
            if (connection.hasConnected) returning.add(connection);
        }
        watch = Timer.schedule(this::watchPlayers, WATCH_SECONDS, WATCH_SECONDS);
        listen(PlayerConnectionConfirmed.class, event -> opened(event.player));
        listen(PlayerLeave.class, event -> {
            own.remove(event.player);
            inside.remove(event.player);
        });
        listen(TapEvent.class, event -> tap(event.player, event.tile));
        listen(WorldLoadBeginEvent.class, event -> stopListening());
    }

    /**
     * Puts the scene into the world with its origin at a tile. Its processors take the first tiles
     * from the bottom left corner that hold no building. A wall there gives way to them, so on a map
     * with a border they stay out of the playing field.
     *
     * <p>A world holds one scene. One that came with a save of this world is replaced; a stage that
     * is still on has to be closed first.
     */
    public static Stage install(Scene scene, int originX, int originY) {
        return new Stage(scene, originX, originY);
    }

    /** Changes a number for everyone, also for those who join later. */
    public void set(Signal.Num signal, double value) {
        change(signal, value);
    }

    /** Changes a text for everyone, also for those who join later. */
    public void set(Signal.Text signal, String value) {
        change(signal, value);
    }

    /** Changes a number for one player, who then keeps it, whatever the others get, until they leave. */
    public void set(Player player, Signal.Num signal, double value) {
        change(player, signal, value);
    }

    /** Changes a text for one player: a greeting, or their own language. */
    public void set(Player player, Signal.Text signal, String value) {
        change(player, signal, value);
    }

    /** The value everyone gets, aside from what single players were given. */
    public double get(Signal.Num signal) {
        requireOwn(signal);
        return (Double) values.get(signal);
    }

    private void change(Signal signal, Object value) {
        requireOwn(signal);
        if (value.equals(values.put(signal, value))) return;
        for (Slot slot : slots.getOrDefault(signal, List.of())) assign(slot.variable, value);
        for (Player player : Groups.player) {
            if (!own.getOrDefault(player, Map.of()).containsKey(signal)) send(player, signal, value);
        }
    }

    private void change(Player player, Signal signal, Object value) {
        requireOwn(signal);
        Object before = own.computeIfAbsent(player, p -> new HashMap<>()).put(signal, value);
        if (!value.equals(before)) send(player, signal, value);
    }

    private void requireOwn(Signal signal) {
        if (!values.containsKey(signal)) throw new IllegalArgumentException(signal + " belongs to another scene");
    }

    /**
     * In a world with pictures the game makes everyone connect anew, also those who only came along
     * from the world before. They did not join, so there must be no {@code PlayerJoin} for them.
     */
    private void opened(Player player) {
        if (returning.remove(player.con)) player.con.hasConnected = true;
        // What changed while they were still downloading the world went past them, so all is sent.
        Map<Signal, Object> theirs = own.getOrDefault(player, Map.of());
        values.forEach((signal, value) -> send(player, signal, theirs.getOrDefault(signal, value)));
    }

    /** {@code Call.syncVariable} only broadcasts, and over UDP, where a change could be lost for good. */
    private void send(Player player, Signal signal, Object value) {
        if (player.con == null || !player.isAdded()) return; // still loading, see opened()
        for (Slot slot : slots.getOrDefault(signal, List.of())) {
            var packet = new SyncVariableCallPacket();
            packet.building = slot.build;
            packet.variable = slot.variable.id;
            packet.value = value;
            player.con.send(packet, true);
        }
    }

    /** The markers and processors of a scene are saved with the world, but the stage behind them is not. */
    private static void removeSaved() {
        for (int id = FIRST_ID; state.markers.has(id); id++) state.markers.remove(id);
        for (Tile tile : world.tiles) {
            if (tile.build instanceof LogicBuild build && TAG.equals(build.tag)) tile.setBlock(Blocks.air);
        }
    }

    private static List<Tile> room(int count) {
        List<Tile> found = new ArrayList<>();
        for (Tile tile : world.tiles) {
            if (found.size() == count) break;
            if (tile.build == null) found.add(tile);
        }
        if (found.size() < count) throw new IllegalStateException("No room for " + count + " world processors");
        return found;
    }

    private void place(Tile tile, SceneCompiler.Program program) {
        processors.add(new Place(tile, tile.block()));
        tile.setBlock(Blocks.worldProcessor, state.rules.defaultTeam);
        LogicBuild build = (LogicBuild) tile.build;
        build.tag = TAG;
        build.updateCode(program.code());
        program.signals().forEach((signal, name) -> {
            Slot slot = new Slot(build, build.executor.optionalVar(name));
            assign(slot.variable, values.get(signal));
            slots.computeIfAbsent(signal, s -> new ArrayList<>()).add(slot);
        });
    }

    private static void assign(LVar variable, Object value) {
        if (value instanceof Double number) variable.setnum(number);
        else variable.setobj(value);
    }

    /**
     * Puts the scene's pictures back among the data assets of the world. Needed after something else
     * has loaded a whole new set of assets: players who join later would see blanks.
     */
    public void restoreImages() {
        if (images.isEmpty()) return;
        Seq<ImageAsset> all = state.data.getImages();
        for (Image.Png image : images) {
            var asset = new ImageAsset();
            asset.setPath("xcore-scene/" + image.name() + ".png");
            asset.updateData(image.bytes());
            all.removeAll(other -> other.name.equals(asset.name));
            all.add(asset);
        }
        // Lists the new pictures for the players. Loading all assets would do it too, but that makes the
        // map's custom content anew, while the tiles still hold the old.
        state.data.reloadAudio();
    }

    private final Expr.Inputs now = new Expr.Inputs() {
        @Override
        public double read(Expr.Input input) {
            if (input == Expr.Input.TIME) return state.tick / 60;
            throw new IllegalStateException("A hotspot is in the same place for everyone, so its group cannot follow the viewer");
        }

        @Override
        public double live(Signal.Num signal) {
            return (Double) values.get(signal);
        }
    };

    private boolean contains(Area area, double tileX, double tileY) {
        double dx = tileX - originX - area.at.x().eval(now), dy = tileY - originY - area.at.y().eval(now);
        double radius = area.hotspot.radius * area.at.scale().eval(now);
        return dx * dx + dy * dy <= radius * radius;
    }

    private void watchPlayers() {
        watchReturning();
        watchHotspots();
    }

    /** The game reports no leave of a player who quits while connecting, but these had joined before. */
    private void watchReturning() {
        for (NetConnection connection : List.copyOf(returning)) {
            if (!connection.hasDisconnected) continue;
            returning.remove(connection);
            if (!connection.hasConnected) Events.fire(new PlayerLeave(connection.player));
        }
    }

    private void watchHotspots() {
        for (Player player : Groups.player.copy(new Seq<>())) {
            Set<Hotspot> in = inside.computeIfAbsent(player, p -> new HashSet<>());
            for (Area area : areas) {
                boolean there = !player.dead() && contains(area, player.x / tilesize, player.y / tilesize);
                if (there && in.add(area.hotspot)) area.hotspot.enter.accept(player);
                else if (!there && in.remove(area.hotspot)) area.hotspot.leave.accept(player);
            }
        }
    }

    private void tap(Player player, Tile tile) {
        if (player == null || tile == null) return;
        // The topmost one: what is added later is drawn over what came before.
        for (int i = areas.size() - 1; i >= 0; i--) {
            if (contains(areas.get(i), tile.x, tile.y)) {
                areas.get(i).hotspot.tap.accept(player);
                return;
            }
        }
    }

    private <T> void listen(Class<T> type, Cons<T> handler) {
        Cons<T> whileOn = event -> {
            if (watch.isScheduled()) handler.get(event);
        };
        Events.on(type, whileOn);
        listeners.add(() -> Events.remove(type, whileOn));
    }

    private void stopListening() {
        watch.cancel();
        // Later, as this can come from one of these very events, and the game's loop over the
        // listeners of an event breaks when one is removed under it.
        Core.app.post(() -> listeners.forEach(Runnable::run));
    }

    /** Takes the scene out of the world, for those who are watching it too. The images stay cached. */
    @Override
    public void close() {
        if (!watch.isScheduled()) return;
        stopListening();
        for (Place place : processors) {
            if (place.tile.build instanceof LogicBuild) place.tile.setNet(place.before);
        }
        for (int id : markers) {
            state.markers.remove(id);
            var packet = new RemoveMarkerCallPacket();
            packet.id = id;
            for (Player player : Groups.player) {
                if (player.con != null) player.con.send(packet, true);
            }
        }
    }
}
