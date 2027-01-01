package org.xcore.scene;

import arc.graphics.Color;

/**
 * Something in a {@link Scene}. Positions are in tiles from the {@link Group} the node is in.
 * Whatever is added later is drawn on top.
 */
public abstract sealed class Node<T extends Node<T>> permits Group, Sprite, Label, Ring, Beam {
    Expr x = Expr.ZERO, y = Expr.ZERO;
    Expr alpha = Expr.ONE;
    Color color = Color.white.cpy();

    @SuppressWarnings("unchecked")
    private T self() {
        return (T) this;
    }

    public T at(double x, double y) {
        return at(Expr.of(x), Expr.of(y));
    }

    public T at(Expr x, Expr y) {
        this.x = x;
        this.y = y;
        return self();
    }

    /** Puts the node on a circle of {@code radius} at {@code degrees}, 0 being right and 90 up. */
    public T orbit(double radius, Expr degrees) {
        return orbit(radius, radius, degrees);
    }

    /** {@link #orbit(double, Expr)} along an ellipse. */
    public T orbit(double radiusX, double radiusY, Expr degrees) {
        return at(degrees.cos().times(radiusX), degrees.sin().times(radiusY));
    }

    public T alpha(double alpha) {
        return alpha(Expr.of(alpha));
    }

    /**
     * Opacity, 0..1. A group's opacity multiplies into what is in it. The client cannot fade text, so
     * a {@link Label} below half opacity shrinks instead.
     */
    public T alpha(Expr alpha) {
        this.alpha = alpha;
        return self();
    }

    /** Tint. Only its red, green and blue count: opacity is {@link #alpha}. */
    public T color(Color color) {
        this.color = color.cpy();
        return self();
    }

    public T color(String hex) {
        return color(Color.valueOf(hex));
    }
}
