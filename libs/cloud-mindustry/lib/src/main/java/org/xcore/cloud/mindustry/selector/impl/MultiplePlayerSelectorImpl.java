package org.xcore.cloud.mindustry.selector.impl;

import arc.struct.Seq;
import mindustry.gen.Player;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.xcore.cloud.mindustry.MindustrySender;
import org.xcore.cloud.mindustry.selector.TargetSelector.MultiplePlayerSelector;
import org.xcore.cloud.mindustry.selector.TargetSelectorSpec;
import org.xcore.cloud.mindustry.selector.engine.SpatialSelectorEngine;

public final class MultiplePlayerSelectorImpl extends SelectorImpl<Player> implements MultiplePlayerSelector {

    public MultiplePlayerSelectorImpl(String rawInput, TargetSelectorSpec spec, SpatialSelectorEngine engine) {
        super(rawInput, spec, engine);
    }

    @Override
    public @NonNull Seq<Player> resolve(@NonNull MindustrySender sender) {
        return engine.resolvePlayers(sender, spec);
    }
}
