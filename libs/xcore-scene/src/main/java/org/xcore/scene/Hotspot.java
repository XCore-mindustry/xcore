package org.xcore.scene;

import mindustry.gen.Player;

import java.util.function.Consumer;

/**
 * A round area that notices players: when their unit flies in or out, and when they click or tap it.
 * It follows its group. The callbacks run on the server's main thread.
 *
 * <p>What the player <em>sees</em> on approach does not need a hotspot, nor the server: use
 * {@link Scene#viewerDistance}.
 */
public final class Hotspot {
    final Group group;
    final double radius;
    Consumer<Player> enter = player -> {}, leave = player -> {}, tap = player -> {};

    Hotspot(Group group, double radius) {
        this.group = group;
        this.radius = radius;
    }

    public Hotspot onEnter(Consumer<Player> handler) {
        enter = handler;
        return this;
    }

    /** Also called for a player whose unit died; not for one who disconnected. */
    public Hotspot onLeave(Consumer<Player> handler) {
        leave = handler;
        return this;
    }

    public Hotspot onTap(Consumer<Player> handler) {
        tap = handler;
        return this;
    }
}
