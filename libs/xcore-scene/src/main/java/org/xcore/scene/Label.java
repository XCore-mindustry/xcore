package org.xcore.scene;

import mindustry.gen.WorldLabel;

import java.util.List;

/**
 * Text in the world, in the game's own font: color tags and icon characters work.
 *
 * <p>Made of parts: strings stay as they are, signals show their current value. At most 400
 * characters altogether when any part is a signal.
 */
public final class Label extends Node<Label> {
    final List<Object> parts;
    Expr size = Expr.ONE;
    byte flags = WorldLabel.flagOutline;

    Label(List<Object> parts) {
        this.parts = parts;
        for (Object part : parts) {
            if (!(part instanceof String) && !(part instanceof Signal)) {
                throw new IllegalArgumentException("A label is made of strings and signals, not " + part);
            }
        }
    }

    boolean live() {
        return parts.stream().anyMatch(part -> part instanceof Signal);
    }

    /** Font size, where 1 is the size of a player's name tag. */
    public Label size(double size) {
        return size(Expr.of(size));
    }

    public Label size(Expr size) {
        this.size = size;
        return this;
    }

    /** Puts the game's translucent dark plate behind the text. */
    public Label plate() {
        flags |= WorldLabel.flagBackground;
        return this;
    }
}
