package org.xcore.cloud.mindustry.selector.impl;

import arc.struct.Seq;
import mindustry.gen.Entityc;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.xcore.cloud.mindustry.MindustrySender;
import org.xcore.cloud.mindustry.selector.SelectorKind;
import org.xcore.cloud.mindustry.selector.TargetSelector;
import org.xcore.cloud.mindustry.selector.TargetSelectorSpec;
import org.xcore.cloud.mindustry.selector.engine.SpatialSelectorEngine;
import org.xcore.cloud.mindustry.selector.exception.NoSuchTargetException;
import org.xcore.cloud.mindustry.selector.exception.TooManyTargetsException;

import java.util.Optional;

abstract class SelectorImpl<T extends Entityc> implements TargetSelector<T> {
    private final String rawInput;
    final TargetSelectorSpec spec;
    final SpatialSelectorEngine engine;

    SelectorImpl(String rawInput, TargetSelectorSpec spec, SpatialSelectorEngine engine) {
        this.rawInput = rawInput;
        this.spec = spec;
        this.engine = engine;
    }

    @Override
    public @NonNull String rawInput() {
        return rawInput;
    }

    @Override
    public @NonNull SelectorKind kind() {
        return spec.kind();
    }

    @Override
    public @NonNull TargetSelectorSpec spec() {
        return spec;
    }

    abstract static class Single<T extends Entityc> extends SelectorImpl<T> implements SingleEntitySelector<T> {
        Single(String rawInput, TargetSelectorSpec spec, SpatialSelectorEngine engine) {
            super(rawInput, spec, engine);
        }

        T single(Seq<T> matches, String type) {
            if (matches.isEmpty()) {
                throw new NoSuchTargetException(rawInput());
            }
            if (matches.size > 1) {
                throw new TooManyTargetsException(rawInput(),
                        "Expected single " + type + " for '" + rawInput() + "' but found " + matches.size);
            }
            return matches.first();
        }

        @Override
        public @NonNull Optional<T> find(@NonNull MindustrySender sender) {
            try {
                return Optional.of(resolve(sender));
            } catch (NoSuchTargetException e) {
                return Optional.empty();
            }
        }
    }
}
