package org.xcore.scene;

/** A regular polygon, or with many sides a circle: its outline, its fill, or an arc of either. */
public final class Ring extends Node<Ring> {
    final Expr radius;
    Expr stroke = Expr.of(0.125);
    Expr rotation = Expr.ZERO;
    Expr from = Expr.ZERO, to = Expr.of(360);
    int sides = 48;
    boolean fill;

    Ring(Expr radius) {
        this.radius = radius;
    }

    /** Line thickness in tiles; one game pixel is 0.125. */
    public Ring stroke(double tiles) {
        return stroke(Expr.of(tiles));
    }

    public Ring stroke(Expr tiles) {
        this.stroke = tiles;
        return this;
    }

    public Ring rotate(Expr degrees) {
        this.rotation = degrees;
        return this;
    }

    /** Draws only the part between two angles: a progress bar when {@code to} is animated. */
    public Ring arc(Expr from, Expr to) {
        this.from = from;
        this.to = to;
        return this;
    }

    /** 6 for a hexagon and so on; the client draws 200 at most. */
    public Ring sides(int sides) {
        if (sides < 3 || sides > 200) throw new IllegalArgumentException("sides: " + sides);
        this.sides = sides;
        return this;
    }

    public Ring filled() {
        this.fill = true;
        return this;
    }
}
