package org.xcore.scene;

import arc.graphics.Color;

/** A straight line from the node's position to another point, fading from one color to another. */
public final class Beam extends Node<Beam> {
    final Expr endX, endY;
    Expr stroke = Expr.of(0.125);
    Color endColor;
    Expr endAlpha = Expr.ONE;

    Beam(Expr endX, Expr endY) {
        this.endX = endX;
        this.endY = endY;
    }

    /** Line thickness in tiles; one game pixel is 0.125. */
    public Beam stroke(double tiles) {
        return stroke(Expr.of(tiles));
    }

    public Beam stroke(Expr tiles) {
        this.stroke = tiles;
        return this;
    }

    /** The color at the far end, and how opaque it is there compared with the near one. */
    public Beam fadeTo(Color color, double alpha) {
        this.endColor = color.cpy();
        this.endAlpha = Expr.of(alpha);
        return this;
    }
}
