package org.xcore.crucible;

/**
 * How close units come before they stop and shoot, as a share of their range. Players do not all
 * fight alike, so a result only counts if it holds for every tactic.
 */
public enum Tactic {
    /** Close in, where every weapon reaches. */
    CLOSE(0.4f),
    /** Keep some distance. */
    NEAR(0.85f),
    /** Stay as far as the longest weapon allows. */
    FAR(1f);

    final float standOff;

    Tactic(float standOff) {
        this.standOff = standOff;
    }
}
