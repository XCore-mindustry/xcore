package org.xcore.crucible;

import java.nio.file.Path;
import java.util.List;

/**
 * What to compare, in a form that a worker process can be started with.
 *
 * @param mode      class name of the {@link Mode}
 * @param base      patches in force now, or null for none
 * @param candidate patches to try instead of them, or null to only look at the present state
 */
record Setup(String mode, Path plan, Path base, Path candidate) {
    private static final String NONE = "-";

    /** The game comes first: like a plugin, a mode may take hold of units as soon as it is made. */
    Mode newMode() {
        Engine.get();
        try {
            return (Mode) Class.forName(mode).getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException | ClassCastException e) {
            throw new IllegalArgumentException(mode + " is not a mode with a public empty constructor", e);
        }
    }

    Plan readPlan() {
        return Plan.read(plan);
    }

    List<Cell> cells() {
        return Cell.of(readPlan(), candidate != null);
    }

    Patches basePatches() {
        return base == null ? Patches.none("now") : Patches.read("now", base);
    }

    Patches candidatePatches() {
        return Patches.read("candidate", candidate);
    }

    List<String> toArguments() {
        return List.of(mode, plan.toString(), argument(base), argument(candidate));
    }

    static Setup fromArguments(String[] arguments) {
        return new Setup(arguments[0], Path.of(arguments[1]), path(arguments[2]), path(arguments[3]));
    }

    private static String argument(Path path) {
        return path == null ? NONE : path.toAbsolutePath().toString();
    }

    private static Path path(String argument) {
        return argument.equals(NONE) ? null : Path.of(argument);
    }
}
