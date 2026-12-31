package org.xcore.crucible;

import mindustry.type.UnitType;

/**
 * Where units stop and shoot. Players do not all fight alike, so a result only counts if it holds
 * for every tactic. Units that die by their own shot go all the way in with any of them.
 */
public enum Tactic {
    /** Well inside the reach of every weapon. */
    CLOSE {
        @Override
        float standOff(UnitType type) {
            return type.range * 0.4f;
        }
    },
    /** What the game does by itself on an attack order: where the shortest weapon reaches. */
    ATTACK {
        @Override
        float standOff(UnitType type) {
            return Math.max(0f, type.range - 10f);
        }
    },
    /** As far as the longest weapon allows, for units that outrange the enemy. */
    FAR {
        @Override
        float standOff(UnitType type) {
            return type.maxRange;
        }
    };

    /** Distance to the target in world units. */
    abstract float standOff(UnitType type);
}
