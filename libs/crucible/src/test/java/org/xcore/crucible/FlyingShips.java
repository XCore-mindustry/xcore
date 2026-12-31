package org.xcore.crucible;

import mindustry.content.UnitTypes;
import mindustry.type.UnitType;

/** Ships in the air, as in HexedCore. */
public final class FlyingShips implements Mode {
    private static UnitType[] ships() {
        return new UnitType[] {
            UnitTypes.risso, UnitTypes.minke, UnitTypes.bryde, UnitTypes.sei, UnitTypes.omura,
            UnitTypes.retusa, UnitTypes.oxynoe, UnitTypes.cyerce, UnitTypes.aegires, UnitTypes.navanax
        };
    }

    @Override
    public void enter() {
        for (UnitType ship : ships()) {
            ship.flying = true;
        }
    }

    @Override
    public void exit() {
        for (UnitType ship : ships()) {
            ship.flying = false;
        }
    }
}
