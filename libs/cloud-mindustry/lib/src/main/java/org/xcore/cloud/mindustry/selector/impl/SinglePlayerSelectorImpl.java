package org.xcore.cloud.mindustry.selector.impl;

import mindustry.gen.Player;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.xcore.cloud.mindustry.MindustrySender;
import org.xcore.cloud.mindustry.selector.TargetSelector.SinglePlayerSelector;
import org.xcore.cloud.mindustry.selector.TargetSelectorSpec;
import org.xcore.cloud.mindustry.selector.engine.SpatialSelectorEngine;

public final class SinglePlayerSelectorImpl extends SelectorImpl.Single<Player> implements SinglePlayerSelector {

    public SinglePlayerSelectorImpl(String rawInput, TargetSelectorSpec spec, SpatialSelectorEngine engine) {
        super(rawInput, spec, engine);
    }

    @Override
    public @NonNull Player resolve(@NonNull MindustrySender sender) {
        return single(engine.resolvePlayers(sender, spec), "player");
    }
}
