package org.xcore.cloud.mindustry.selector.impl;

import arc.struct.Seq;
import mindustry.gen.Unit;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.xcore.cloud.mindustry.MindustrySender;
import org.xcore.cloud.mindustry.selector.TargetSelector.MultipleUnitSelector;
import org.xcore.cloud.mindustry.selector.TargetSelectorSpec;
import org.xcore.cloud.mindustry.selector.engine.SpatialSelectorEngine;

public final class MultipleUnitSelectorImpl extends SelectorImpl<Unit> implements MultipleUnitSelector {

    public MultipleUnitSelectorImpl(String rawInput, TargetSelectorSpec spec, SpatialSelectorEngine engine) {
        super(rawInput, spec, engine);
    }

    @Override
    public @NonNull Seq<Unit> resolve(@NonNull MindustrySender sender) {
        return engine.resolveUnits(sender, spec);
    }
}
