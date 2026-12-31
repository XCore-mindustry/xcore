package org.xcore.crucible;

import mindustry.ai.UnitCommand;
import mindustry.ai.types.CommandAI;
import mindustry.entities.Units;
import mindustry.gen.Teamc;

/**
 * A unit under a player's command, as far as shooting goes. It moves in a straight line instead of
 * asking the path finder, which answers from its own thread and would make fights unrepeatable.
 */
final class FieldAI extends CommandAI {
    private static final float SMOOTH = 40f;

    private final float standOff;
    private Teamc goal;

    FieldAI(Tactic tactic) {
        standOff = tactic.standOff;
        // Units that repair or build by default come to fight here.
        command = UnitCommand.moveCommand;
    }

    void advanceOn(Teamc next) {
        goal = next;
    }

    @Override
    public void defaultBehavior() {
        updateVisuals();
        updateTargeting();
        if (goal == null || invalid(goal)) {
            faceTarget();
            return;
        }
        if (unit.type.circleTarget) {
            target = goal;
            circleAttack(unit.type.circleTargetRadius);
            return;
        }
        moveTo(goal, unit.range() * standOff, SMOOTH);
        if (Units.invalidateTarget(target, unit, unit.range()) && unit.type.omniMovement) {
            unit.lookAt(goal);
        } else {
            faceTarget();
        }
    }
}
