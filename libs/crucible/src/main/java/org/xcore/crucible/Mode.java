package org.xcore.crucible;

import mindustry.game.Rules;

/**
 * What a game mode changes in the game by its own code. Patches are not part of it: they are what
 * is being tested. Needs a public constructor without parameters, because every worker process
 * creates its own.
 */
public interface Mode {
    /** The game as it comes, without a mode. */
    final class Vanilla implements Mode {
    }

    default String name() {
        return getClass().getSimpleName();
    }

    /** Sets the rules of the mode, before patches are applied. */
    default void rules(Rules rules) {
    }

    /** Changes content the way the mode does when a round starts, after patches are applied. */
    default void enter() {
    }

    /** Undoes {@link #enter()}, before patches are taken back. */
    default void exit() {
    }
}
