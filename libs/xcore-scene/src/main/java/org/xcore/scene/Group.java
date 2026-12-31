package org.xcore.scene;

import java.util.ArrayList;
import java.util.List;

/**
 * Nodes that move, turn, scale and fade together. Groups nest, and cost nothing by themselves: they
 * are worked into the formulas of what is in them.
 */
public final class Group extends Node<Group> {
    final List<Node<?>> children = new ArrayList<>();
    final List<Hotspot> hotspots = new ArrayList<>();
    Expr scale = Expr.ONE;
    Expr rotation = Expr.ZERO;
    boolean glowing;

    Group() {}

    public Group scale(double scale) {
        return scale(Expr.of(scale));
    }

    public Group scale(Expr scale) {
        this.scale = scale;
        return this;
    }

    /** Turns the group about its own position. Text is carried along but stays level. */
    public Group rotate(Expr degrees) {
        this.rotation = degrees;
        return this;
    }

    /**
     * Draws what is in the group over the darkness of a map with lighting, so it seems to give light
     * itself. That is also over units and bullets: keep it to lamps, sparks and the like.
     */
    public Group glowing() {
        this.glowing = true;
        return this;
    }

    public Group group() {
        return add(new Group());
    }

    public Sprite sprite(Image image) {
        return add(new Sprite(image));
    }

    public Label label(Object... parts) {
        return add(new Label(List.of(parts)));
    }

    public Ring ring(double radius) {
        return ring(Expr.of(radius));
    }

    public Ring ring(Expr radius) {
        return add(new Ring(radius));
    }

    /** A line between two points of this group. */
    public Beam beam(double x, double y, double endX, double endY) {
        return add(new Beam(Expr.of(endX), Expr.of(endY))).at(x, y);
    }

    public Beam beam(Expr x, Expr y, Expr endX, Expr endY) {
        return add(new Beam(endX, endY)).at(x, y);
    }

    /** A round area at this group's position, following it, that notices players: see {@link Hotspot}. */
    public Hotspot hotspot(double radius) {
        Hotspot hotspot = new Hotspot(this, radius);
        hotspots.add(hotspot);
        return hotspot;
    }

    private <N extends Node<N>> N add(N node) {
        children.add(node);
        return node;
    }
}
