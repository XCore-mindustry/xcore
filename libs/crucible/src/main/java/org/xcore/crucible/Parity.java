package org.xcore.crucible;

/**
 * The smallest fleet that takes a row of turrets down.
 *
 * @param units     size of that fleet, or of the largest one tried
 * @param held      the turrets held against even the largest fleet, so the true figures are higher
 * @param costRatio price of the fleet over the price of the turrets; above 1 defence pays off
 * @param perTile   price of the fleet per map tile the turrets take up
 */
public record Parity(int units, boolean held, double costRatio, double perTile) {
    /** Fleets dearer than this many times the turrets are not tried. */
    static final double MAX_COST_RATIO = 4;
    static final int MAX_UNITS = 120;
    /** The search stops once the size is known to one part in this many. */
    private static final int PRECISION = 16;

    static Parity find(Arena arena, String unit, Turrets turrets, Tactic tactic, int seeds) {
        double unitPrice = arena.unitPrice(unit);
        double turretPrice = arena.blockPrice(turrets.block()) * turrets.count();
        int tiles = arena.tiles(turrets);
        int limit = (int) Math.clamp(MAX_COST_RATIO * turretPrice / unitPrice, 2, MAX_UNITS);

        int loses = 0;
        int wins = 1;
        boolean held = false;
        while (!breaks(arena, unit, wins, turrets, tactic, seeds)) {
            loses = wins;
            if (wins == limit) {
                held = true;
                break;
            }
            wins = Math.min(limit, wins * 2);
        }
        while (!held && wins - loses > Math.max(1, wins / PRECISION)) {
            int middle = (loses + wins) / 2;
            if (breaks(arena, unit, middle, turrets, tactic, seeds)) {
                wins = middle;
            } else {
                loses = middle;
            }
        }
        double fleetPrice = wins * unitPrice;
        return new Parity(wins, held, fleetPrice / turretPrice, fleetPrice / tiles);
    }

    private static boolean breaks(Arena arena, String unit, int count, Turrets turrets, Tactic tactic, int seeds) {
        int won = 0;
        for (int seed = 1; seed <= seeds; seed++) {
            if (arena.siege(new Squad(unit, count), turrets, tactic, seed).attackersWon()) {
                won++;
            }
        }
        return won * 2 > seeds;
    }
}
