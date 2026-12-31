package org.xcore.crucible;

import mindustry.Vars;
import mindustry.type.ItemStack;
import mindustry.type.UnitType;
import mindustry.world.Block;

/** What things cost under the patches in force: amounts weighted by the game's own item cost, times the rules. */
final class Prices {
    /** More upgrades than any unit has; stops a patch whose upgrades go round in a circle. */
    private static final int MAX_UPGRADES = 16;

    private Prices() {
    }

    static double of(Block block) {
        return price(of(block.requirements), Vars.state.rules.buildCostMultiplier, block.name);
    }

    /** The unit with every upgrade it went through. The engine caches its own total across patches. */
    static double of(UnitType unit) {
        double total = 0;
        UnitType step = unit;
        for (int i = 0; step != null; i++) {
            if (i == MAX_UPGRADES) {
                throw new IllegalArgumentException(unit.name + " is upgraded from itself");
            }
            UnitType[] previous = {null};
            total += price(of(step.getRequirements(previous, null)), Vars.state.rules.unitCostMultiplier, step.name);
            step = previous[0];
        }
        return total;
    }

    private static double of(ItemStack[] stacks) {
        double total = 0;
        if (stacks != null) {
            for (ItemStack stack : stacks) {
                total += stack.amount * stack.item.cost;
            }
        }
        return total;
    }

    private static double price(double items, float multiplier, String name) {
        if (items <= 0) {
            throw new IllegalArgumentException(name + " has no price: nothing builds it");
        }
        if (!(multiplier > 0)) {
            throw new IllegalArgumentException(name + " has no price: the rules make it free");
        }
        return items * multiplier;
    }
}
