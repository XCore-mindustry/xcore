package org.xcore.cloud.mindustry.selector.parser;

import mindustry.gen.Groups;
import mindustry.gen.Player;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.incendo.cloud.context.CommandContext;
import org.incendo.cloud.context.CommandInput;
import org.incendo.cloud.parser.ArgumentParseResult;
import org.incendo.cloud.parser.ArgumentParser;
import org.incendo.cloud.parser.ParserDescriptor;
import org.xcore.cloud.mindustry.MindustryCommandManager;
import org.xcore.cloud.mindustry.SimulationExecutor;
import org.xcore.cloud.mindustry.parser.PlayerNameInput;
import org.xcore.cloud.mindustry.selector.SelectorKind;
import org.xcore.cloud.mindustry.selector.SelectorRestrictions;
import org.xcore.cloud.mindustry.selector.TargetSelector.MultiplePlayerSelector;
import org.xcore.cloud.mindustry.selector.TargetSelector.MultipleUnitSelector;
import org.xcore.cloud.mindustry.selector.TargetSelector.SinglePlayerSelector;
import org.xcore.cloud.mindustry.selector.TargetSelector.SingleUnitSelector;
import org.xcore.cloud.mindustry.selector.TargetSelectorSpec;
import org.xcore.cloud.mindustry.selector.engine.SelectorGuard;
import org.xcore.cloud.mindustry.selector.engine.SpatialSelectorEngine;
import org.xcore.cloud.mindustry.selector.exception.SelectorDeniedException;
import org.xcore.cloud.mindustry.selector.exception.SelectorException;
import org.xcore.cloud.mindustry.selector.exception.SelectorParseException;
import org.xcore.cloud.mindustry.selector.exception.TooManyTargetsException;
import org.xcore.cloud.mindustry.selector.impl.MultiplePlayerSelectorImpl;
import org.xcore.cloud.mindustry.selector.impl.MultipleUnitSelectorImpl;
import org.xcore.cloud.mindustry.selector.impl.SinglePlayerSelectorImpl;
import org.xcore.cloud.mindustry.selector.impl.SingleUnitSelectorImpl;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

public final class TargetSelectorParsers {

    private TargetSelectorParsers() {}

    public static <C> ParserDescriptor<C, SinglePlayerSelector> singlePlayerSelector(SpatialSelectorEngine engine) {
        return singlePlayerSelector(engine, SelectorRestrictions.NONE);
    }

    public static <C> ParserDescriptor<C, SinglePlayerSelector> singlePlayerSelector(SpatialSelectorEngine engine, SelectorRestrictions restrictions) {
        return ParserDescriptor.of(new SelectorParser<>(restrictions, (token, spec) -> {
            requirePlayer(spec);
            requireSingle(token, spec, "players", "target");
            return new SinglePlayerSelectorImpl(token, spec, engine);
        }), SinglePlayerSelector.class);
    }

    public static <C> ParserDescriptor<C, MultiplePlayerSelector> multiplePlayerSelector(SpatialSelectorEngine engine) {
        return multiplePlayerSelector(engine, SelectorRestrictions.NONE);
    }

    public static <C> ParserDescriptor<C, MultiplePlayerSelector> multiplePlayerSelector(SpatialSelectorEngine engine, SelectorRestrictions restrictions) {
        return ParserDescriptor.of(new SelectorParser<>(restrictions, (token, spec) -> {
            requirePlayer(spec);
            return new MultiplePlayerSelectorImpl(token, spec, engine);
        }), MultiplePlayerSelector.class);
    }

    public static <C> ParserDescriptor<C, SingleUnitSelector> singleUnitSelector(SpatialSelectorEngine engine) {
        return singleUnitSelector(engine, SelectorRestrictions.NONE);
    }

    public static <C> ParserDescriptor<C, SingleUnitSelector> singleUnitSelector(SpatialSelectorEngine engine, SelectorRestrictions restrictions) {
        return ParserDescriptor.of(new SelectorParser<>(restrictions, (token, spec) -> {
            if (spec.isPlayerOnly() && spec.kind() != SelectorKind.SELF) {
                throw new SelectorDeniedException(spec.kind());
            }
            requireSingle(token, spec, "units", "unit");
            return new SingleUnitSelectorImpl(token, spec, engine);
        }), SingleUnitSelector.class);
    }

    public static <C> ParserDescriptor<C, MultipleUnitSelector> multipleUnitSelector(SpatialSelectorEngine engine) {
        return multipleUnitSelector(engine, SelectorRestrictions.NONE);
    }

    public static <C> ParserDescriptor<C, MultipleUnitSelector> multipleUnitSelector(SpatialSelectorEngine engine, SelectorRestrictions restrictions) {
        return ParserDescriptor.of(new SelectorParser<>(restrictions, (token, spec) ->
                new MultipleUnitSelectorImpl(token, spec, engine)), MultipleUnitSelector.class);
    }

    private static void requirePlayer(TargetSelectorSpec spec) {
        if (spec.kind() == SelectorKind.ALL_ENTITIES) {
            throw new SelectorDeniedException(spec.kind());
        }
    }

    private static void requireSingle(String token, TargetSelectorSpec spec, String targets, String expected) {
        if (spec.kind().defaultMultiple() && spec.limit() > 1) {
            throw new TooManyTargetsException(token, "Selector '" + token + "' targets multiple " + targets + " where single " + expected + " expected");
        }
    }

    private record SelectorParser<C, T>(
            SelectorRestrictions restrictions,
            BiFunction<String, TargetSelectorSpec, T> factory
    ) implements ArgumentParser<C, T>, TargetSelectorSuggestionProvider<C> {

        @Override
        public @NonNull ArgumentParseResult<T> parse(
                @NonNull CommandContext<C> context,
                @NonNull CommandInput input
        ) {
            String token = input.peekString().startsWith("@")
                    ? input.readString()
                    : PlayerNameInput.read(input, onlinePlayerNames(context));
            try {
                TargetSelectorSpec spec = SelectorSyntaxParser.parse(token);
                restrictions.enforce(spec);
                T value = factory.apply(token, spec);
                SelectorGuard.checkGuard(context, spec);
                return ArgumentParseResult.success(value);
            } catch (SelectorException ex) {
                // Anything else (a resolution off the simulation thread, a bug) is not the input's fault:
                // it propagates and is reported as an unexpected failure, with its text kept in the log.
                return ArgumentParseResult.failure(new SelectorParseException(getClass(), context, ex));
            }
        }

        /**
         * Names a literal may match over several words. The player group is game state, so off the
         * simulation thread a literal is one word.
         */
        private static List<String> onlinePlayerNames(CommandContext<?> context) {
            SimulationExecutor simulation = context.getOrDefault(MindustryCommandManager.SIMULATION_EXECUTOR, null);
            if (simulation != null && !simulation.isOnThread()) {
                return List.of();
            }
            List<String> names = new ArrayList<>();
            for (Player player : Groups.player) {
                names.add(player.plainName());
            }
            return names;
        }
    }
}
