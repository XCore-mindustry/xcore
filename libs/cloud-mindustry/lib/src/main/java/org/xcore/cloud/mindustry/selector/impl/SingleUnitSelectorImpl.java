package org.xcore.cloud.mindustry.selector.impl;

import mindustry.gen.Unit;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.xcore.cloud.mindustry.MindustrySender;
import org.xcore.cloud.mindustry.selector.TargetSelector.SingleUnitSelector;
import org.xcore.cloud.mindustry.selector.TargetSelectorSpec;
import org.xcore.cloud.mindustry.selector.engine.SpatialSelectorEngine;

public final class SingleUnitSelectorImpl extends SelectorImpl.Single<Unit> implements SingleUnitSelector {

    public SingleUnitSelectorImpl(String rawInput, TargetSelectorSpec spec, SpatialSelectorEngine engine) {
        super(rawInput, spec, engine);
    }

    @Override
    public @NonNull Unit resolve(@NonNull MindustrySender sender) {
        return single(engine.resolveUnits(sender, spec), "unit");
    }
}
