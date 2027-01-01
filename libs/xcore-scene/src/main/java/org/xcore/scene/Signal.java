package org.xcore.scene;

/**
 * A named value the server can change while the scene is on: {@link Stage#set}. It is the only thing
 * about a running scene that crosses the network, and only when it changes.
 *
 * <p>Created by {@link Scene#number} and {@link Scene#text}; compared by identity.
 */
public abstract sealed class Signal {
    final String name;

    private Signal(String name) {
        this.name = name;
    }

    public String name() {
        return name;
    }

    abstract Object initial();

    @Override
    public String toString() {
        return getClass().getSimpleName() + "(" + name + ")";
    }

    /** A number: usable in any {@link Expr} and in the text of a {@link Label}. */
    public static final class Num extends Signal {
        final double initial;

        Num(String name, double initial) {
            super(name);
            this.initial = initial;
        }

        /** The value as an expression. It jumps when set; soften it with {@link Expr#eased}. */
        public Expr value() {
            return new Expr.Live(this);
        }

        @Override
        Object initial() {
            return initial;
        }
    }

    /** A piece of text for a {@link Label}. */
    public static final class Text extends Signal {
        final String initial;

        Text(String name, String initial) {
            super(name);
            this.initial = initial;
        }

        @Override
        Object initial() {
            return initial;
        }
    }
}
