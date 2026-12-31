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
            return new double[] {parity.units(), parity.held() ? 1 : 0, parity.costRatio(), parity.perTile()};
        }

        static Parity parity(double[] result) {
            return new Parity((int) result[0], result[1] != 0, result[2], result[3]);
        }
    }

    /** Result: how many units fought on each side, and the mean margin of the strong one. */
    record Duel(boolean candidate, Plan.Pair pair, double budget, Tactic tactic) implements Cell {
        @Override
        public double[] play(Arena arena, int seeds) {
            double strongPrice = arena.unitPrice(pair.strong());
            int strong = (int) Math.max(1, Math.round(budget / strongPrice));
            // From what the strong side really costs: a few dear units miss the budget by a lot.
            int weak = (int) Math.max(1, Math.round(strong * strongPrice / arena.unitPrice(pair.weak())));
            double margin = 0;
            for (int seed = 1; seed <= seeds; seed++) {
                margin += arena.duel(new Squad(pair.strong(), strong), new Squad(pair.weak(), weak), tactic, seed)
                        .margin();
            }
            return new double[] {strong, weak, margin / seeds};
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
