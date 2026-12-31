package org.xcore.crucible;

/**
 * How one fight ended.
 *
 * @param attackerLeft share of its health the attacking side has left, 0 to 1
 * @param defenderLeft the same for the defending side
 * @param seconds      game time the fight took
 */
public record Battle(float attackerLeft, float defenderLeft, float seconds) {
    /** Whether the attackers cleared the field. A fight nobody finishes is a successful defence. */
    public boolean attackersWon() {
        return defenderLeft <= 0f && attackerLeft > 0f;
    }

    /** What the winner has left, below zero when the defenders are ahead: 1 to -1. */
    public float margin() {
        return attackerLeft - defenderLeft;
    }
}
