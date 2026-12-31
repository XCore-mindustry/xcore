package org.xcore.scene;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A picture that moves, described once and played by every client on its own.
 *
 * <pre>{@code
 * Scene scene = new Scene();
 * Signal.Num online = scene.number("online", 0);
 *
 * Group planet = scene.root().group().orbit(20, Expr.spin(120));
 * planet.sprite(surface).size(8).rotate(Expr.spin(40));
 * planet.label("[accent]PvP[]  ", online).at(0, 6);
 * planet.hotspot(4).onTap(player -> Call.connect(player.con, ip, port));
 *
 * Stage stage = Stage.install(scene, centerX, centerY);   // on WorldLoadEvent
 * stage.set(online, 12);
 * }</pre>
 *
 * <p>The scene itself holds no state of a running world, so one scene can be installed again after
 * a map change.
 */
public final class Scene {
    final Group root = new Group();
    final Map<String, Signal> signals = new LinkedHashMap<>();

    /** Everything drawn is in here. Its origin is the tile the stage is installed at. */
    public Group root() {
        return root;
    }

    public Signal.Num number(String name, double initial) {
        return declare(new Signal.Num(name, initial));
    }

    public Signal.Text text(String name, String initial) {
        return declare(new Signal.Text(name, initial));
    }

    private <S extends Signal> S declare(S signal) {
        if (signals.putIfAbsent(signal.name, signal) != null) {
            throw new IllegalArgumentException("Two signals are named " + signal.name);
        }
        return signal;
    }

    /**
     * How far the watching player's unit is from {@code group}, in tiles; very far while they have
     * no unit. Each player sees their own distance, and the server takes no part in it.
     *
     * <p>Place the group, and the groups it is in, before asking: the answer uses where they are now.
     */
    public Expr viewerDistance(Group group) {
        Transform at = Transform.of(this, group);
        Expr alive = new Expr.Read(Expr.Input.VIEWER_ALIVE);
        return new Expr.Apply(Expr.Op.LEN,
                new Expr.Read(Expr.Input.VIEWER_X).minus(at.x()),
                new Expr.Read(Expr.Input.VIEWER_Y).minus(at.y()))
                .plus(alive.mix(1e6, 0));
    }

    List<Hotspot> hotspots() {
        List<Hotspot> found = new ArrayList<>();
        collect(root, found);
        return found;
    }

    private static void collect(Group group, List<Hotspot> into) {
        into.addAll(group.hotspots);
        for (Node<?> child : group.children) {
            if (child instanceof Group inner) collect(inner, into);
        }
    }
}
