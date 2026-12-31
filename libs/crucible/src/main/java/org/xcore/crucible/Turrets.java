package org.xcore.crucible;

/**
 * A row of turrets.
 *
 * @param block   turret name, {@code ripple}
 * @param ammo    item or liquid it shoots, or null for one that needs only power
 * @param coolant liquid it is cooled with, or null
 */
public record Turrets(String block, String ammo, String coolant, int count) {
    public Turrets {
        if (count < 1) {
            throw new IllegalArgumentException("Need at least one " + block);
        }
    }

    public Turrets(String block, String ammo, int count) {
        this(block, ammo, null, count);
    }

    @Override
    public String toString() {
        return block + (ammo == null ? "" : "/" + ammo) + (coolant == null ? "" : "+" + coolant) + " x" + count;
    }
}
