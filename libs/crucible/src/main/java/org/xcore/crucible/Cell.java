package org.xcore.crucible;

import java.util.ArrayList;
import java.util.List;

/**
 * One figure of the report: the smallest piece of work, given to whichever process is free. Its
 * result depends on nothing but the cell itself, so the report is the same with any number of them.
 *
 * @param candidate whether it is fought with the new patches or with the present ones
 */
sealed interface Cell {
    boolean candidate();

    double[] play(Arena arena, int seeds);

    /** Result: the fields of {@link Parity}. */
    record Siege(boolean candidate, String unit, Turrets turrets, Tactic tactic) implements Cell {
        @Override
        public double[] play(Arena arena, int seeds) {
            Parity parity = Parity.find(arena, unit, turrets, tactic, seeds);
            return new double[] {parity.units(), parity.bound().ordinal(), parity.costRatio(), parity.perTile()};
        }

        static Parity parity(double[] result) {
            return new Parity((int) result[0], Parity.Bound.values()[(int) result[1]], result[2], result[3]);
        }
    }

    /** Result: how many units fought on each side, and the mean margin of the strong one. */
    record Duel(boolean candidate, Plan.Pair pair, double budget, Tactic tactic) implements Cell {
        private static final double EQUAL = 0.05;

        @Override
        public double[] play(Arena arena, int seeds) {
            double strongPrice = arena.unitPrice(pair.strong());
            double weakPrice = arena.unitPrice(pair.weak());
            int strong = (int) Math.max(1, Math.ceil(budget / strongPrice));
            // Whole units rarely cost the same on both sides, so the sides grow until they nearly do.
            int most = 4 * strong + (int) Math.ceil(4 * weakPrice / strongPrice);
            int best = strong;
            for (int count = strong; count <= most && gap(best, strongPrice, weakPrice) > EQUAL; count++) {
                if (gap(count, strongPrice, weakPrice) < gap(best, strongPrice, weakPrice)) {
                    best = count;
                }
            }
            strong = best;
            int weak = matching(strong, strongPrice, weakPrice);
            double margin = 0;
            for (int seed = 1; seed <= seeds; seed++) {
                margin += arena.duel(new Squad(pair.strong(), strong), new Squad(pair.weak(), weak), tactic, seed)
                        .margin();
            }
            return new double[] {strong, weak, margin / seeds};
        }

        /** The number of weak units closest in price, but not below the budget. */
        private int matching(int strong, double strongPrice, double weakPrice) {
            return (int) Math.max(Math.ceil(budget / weakPrice), Math.round(strong * strongPrice / weakPrice));
        }

        /** Difference between the prices of the two sides, as a share of the strong one's. */
        private double gap(int strong, double strongPrice, double weakPrice) {
            return Math.abs(matching(strong, strongPrice, weakPrice) * weakPrice / (strong * strongPrice) - 1);
        }
    }

    static List<Cell> of(Plan plan, boolean withCandidate) {
        List<Cell> cells = new ArrayList<>();
        for (boolean candidate : withCandidate ? new boolean[] {false, true} : new boolean[] {false}) {
            for (Tactic tactic : Tactic.values()) {
                for (Turrets turrets : plan.siege().turrets()) {
                    for (String unit : plan.siege().units()) {
                        cells.add(new Siege(candidate, unit, turrets, tactic));
                    }
                }
                for (Plan.Pair pair : plan.duels().pairs()) {
                    cells.add(new Duel(candidate, pair, plan.duels().budget(), tactic));
                }
            }
        }
        return List.copyOf(cells);
    }
}
