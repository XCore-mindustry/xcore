package org.xcore.crucible;

/**
 * The smallest fleet that takes a row of turrets down.
 *
 * @param units     size of that fleet, or of the largest one tried
 * @param bound     whether the figures are exact
 * @param costRatio price of the fleet over the price of the turrets; above 1 defence pays off. The
 *                  fleet is not rounded to whole units here: how narrow the last defeat and the
 *                  first victory were tells where between them the balance lies
 * @param perTile   the same price per map tile the turrets take up
 */
public record Parity(int units, Bound bound, double costRatio, double perTile) {
    /** What a figure says about the true one. */
    public enum Bound {
        EXACT,
        /** The turrets held against the largest fleet tried: the true figure is higher. */
        ABOVE,
        /** One unit is enough, and there is no smaller fleet: the row is too small for this unit. */
        BELOW
    }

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
        double defeat = 0;
        int wins = 1;
        double victory = margin(arena, unit, wins, turrets, tactic, seeds);
        while (victory <= 0 && wins < limit) {
            loses = wins;
            defeat = victory;
            wins = Math.min(limit, wins * 2);
            victory = margin(arena, unit, wins, turrets, tactic, seeds);
        }
        if (victory <= 0) {
            return of(wins, Bound.ABOVE, wins * unitPrice, turretPrice, tiles);
        }
        while (wins - loses > Math.max(1, wins / PRECISION)) {
            int middle = (loses + wins) / 2;
            double margin = margin(arena, unit, middle, turrets, tactic, seeds);
            if (margin > 0) {
                wins = middle;
                victory = margin;
            } else {
                loses = middle;
                defeat = margin;
            }
        }
        if (wins == 1) {
            return of(1, Bound.BELOW, unitPrice, turretPrice, tiles);
        }
        double balance = loses + (wins - loses) * defeat / (defeat - victory);
        return of(wins, Bound.EXACT, balance * unitPrice, turretPrice, tiles);
    }

    private static Parity of(int units, Bound bound, double fleetPrice, double turretPrice, int tiles) {
        return new Parity(units, bound, fleetPrice / turretPrice, fleetPrice / tiles);
    }

    /** What the winner has left on average, below zero for the turrets. Turrets that stand have won. */
    private static double margin(Arena arena, String unit, int count, Turrets turrets, Tactic tactic, int seeds) {
        double sum = 0;
        for (int seed = 1; seed <= seeds; seed++) {
            Battle battle = arena.siege(new Squad(unit, count), turrets, tactic, seed);
            sum += battle.attackersWon() ? battle.attackerLeft() : -battle.defenderLeft();
        }
        return sum / seeds;
    }
}
