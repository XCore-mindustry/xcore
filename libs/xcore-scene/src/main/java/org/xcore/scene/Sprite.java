package org.xcore.scene;

/** A picture, {@code width} by {@code height} tiles. */
public final class Sprite extends Node<Sprite> {
    final Image image;
    Expr width = Expr.ONE, height = Expr.ONE;
    Expr rotation = Expr.ZERO;

    Sprite(Image image) {
        this.image = image;
    }

    public Sprite size(double side) {
        return size(Expr.of(side));
    }

    public Sprite size(Expr side) {
        return size(side, side);
    }

    public Sprite size(double width, double height) {
        return size(Expr.of(width), Expr.of(height));
    }

    /** A negative width or height mirrors the picture. */
    public Sprite size(Expr width, Expr height) {
        this.width = width;
        this.height = height;
        return this;
    }

    public Sprite rotate(double degrees) {
        return rotate(Expr.of(degrees));
    }

    /** Degrees, counterclockwise. */
    public Sprite rotate(Expr degrees) {
        this.rotation = degrees;
        return this;
    }
}
