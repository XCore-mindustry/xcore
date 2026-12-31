package org.xcore.crucible;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.ToDoubleFunction;

/** The figures as Markdown. Where there is a candidate, a cell reads "now → candidate". */
final class Report {
    private static final String OK = "ok";
    private static final String LOW = "**low**";
    private static final String HIGH = "**high**";
    /** The tactic decides whether the target is met. */
    private static final String MIXED = "*mixed*";
    /** The fights only gave a bound, on the wrong side of the target. */
    private static final String UNKNOWN = "*unknown*";

    private final Setup setup;
    private final Plan plan;
    private final List<Cell> cells;
    private final double[][] results;
    private int figures;
    private int inTargetNow;
    private int inTargetCandidate;

    Report(Setup setup, Plan plan, List<Cell> cells, double[][] results) {
        this.setup = setup;
        this.plan = plan;
        this.cells = cells;
        this.results = results;
    }

    static String number(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    /**
     * The first part of every report.
     *
     * @param inForce mistakes in the patches that the tested ones are compared with
     */
    static String audit(String mode, Audit audit, List<String> inForce) {
        StringBuilder text = new StringBuilder("# Crucible: ").append(mode).append("\n\n## Patches\n\n");
        if (audit.problems().isEmpty()) {
            text.append("No problems.\n");
        } else {
            problems(text, audit.problems());
        }
        if (!inForce.isEmpty()) {
            text.append("\nThe patches in force now have mistakes too. The figures for \"now\" are fought with ")
                    .append("these files as they are, like on the server:\n\n");
            problems(text, inForce);
        }
        for (Audit.Move move : audit.moves()) {
            text.append("\n## What the mode does to weapons against units it ")
                    .append(move.flying() ? "takes into the air" : "takes out of the air").append("\n\n")
                    .append("Estimated damage per second against ").append(String.join(", ", move.units()))
                    .append(".\n\n| Attacker | Vanilla | Now |\n|---|---:|---:|\n");
            for (Audit.Shift shift : move.shifts()) {
                text.append(String.format(Locale.ROOT, "| %s | %.0f | %.0f |%n",
                        shift.attacker(), shift.vanilla(), shift.now()));
            }
        }
        return text.toString();
    }

    private static void problems(StringBuilder text, List<String> problems) {
        problems.forEach(problem -> text.append("- ").append(problem.replace("\n", " ")).append('\n'));
    }

    String fights() {
        StringBuilder text = new StringBuilder();
        if (!plan.siege().turrets().isEmpty()) {
            siege(text);
        }
        if (!plan.duels().pairs().isEmpty()) {
            duels(text);
        }
        text.append("\n## In target\n\n").append("Now ").append(inTargetNow).append(" of ").append(figures);
        if (setup.candidate() != null) {
            text.append(", with the candidate ").append(inTargetCandidate).append(" of ").append(figures);
        }
        return text.append(".\n").toString();
    }

    private void siege(StringBuilder text) {
        Plan.Range target = plan.siege().parity();
        text.append("\n## Siege\n\n")
                .append("Price of the smallest fleet that takes the turrets down over the price of the turrets. ")
                .append("Target ").append(target).append("; above 1 defence pays off. ")
                .append("The range covers the tactics ").append(Arrays.toString(Tactic.values())).append(". ")
                .append("\"<\" means one unit is enough and the row is too small to tell more, ")
                .append("\">\" that no fleet tried was.\n\n");
        siegeTable(text, Parity::costRatio, target);
        text.append("\nPrice of the same fleet per map tile of turret, for when space is short:\n\n");
        siegeTable(text, Parity::perTile, null);
    }

    private void siegeTable(StringBuilder text, ToDoubleFunction<Parity> figure, Plan.Range target) {
        text.append("| Turrets |");
        plan.siege().units().forEach(unit -> text.append(' ').append(unit).append(" |"));
        text.append("\n|---|").append("---|".repeat(plan.siege().units().size())).append('\n');
        for (Turrets turrets : plan.siege().turrets()) {
            text.append("| ").append(turrets).append(" |");
            for (String unit : plan.siege().units()) {
                Spread now = siege(false, unit, turrets, figure);
                Spread candidate = setup.candidate() == null ? null : siege(true, unit, turrets, figure);
                text.append(' ').append(compare(now, candidate, target)).append(" |");
            }
            text.append('\n');
        }
    }

    private Spread siege(boolean candidate, String unit, Turrets turrets, ToDoubleFunction<Parity> figure) {
        List<Figure> figures = new ArrayList<>();
        for (int i = 0; i < cells.size(); i++) {
            if (cells.get(i) instanceof Cell.Siege cell && cell.candidate() == candidate
                    && cell.unit().equals(unit) && cell.turrets().equals(turrets)) {
                Parity parity = Cell.Siege.parity(results[i]);
                figures.add(new Figure(figure.applyAsDouble(parity), parity.bound()));
            }
        }
        return new Spread(figures);
    }

    private void duels(StringBuilder text) {
        Plan.Range target = plan.duels().left();
        text.append("\n## Duels at equal price\n\n")
                .append("Share of its health the unit meant to win has left; below zero it loses, and that is ")
                .append("what its enemy has left. Target ").append(target).append(".\n\n")
                .append("| Meant to win | Against | Left |\n|---|---|---|\n");
        for (Plan.Pair pair : plan.duels().pairs()) {
            List<String> strong = new ArrayList<>();
            List<String> weak = new ArrayList<>();
            Spread now = duel(false, pair, strong, weak);
            Spread candidate = setup.candidate() == null ? null : duel(true, pair, strong, weak);
            text.append("| ").append(pair.strong()).append(" x").append(String.join(" → ", strong))
                    .append(" | ").append(pair.weak()).append(" x").append(String.join(" → ", weak))
                    .append(" | ").append(compare(now, candidate, target)).append(" |\n");
        }
    }

    private Spread duel(boolean candidate, Plan.Pair pair, List<String> strong, List<String> weak) {
        List<Figure> figures = new ArrayList<>();
        for (int i = 0; i < cells.size(); i++) {
            if (cells.get(i) instanceof Cell.Duel cell && cell.candidate() == candidate && cell.pair().equals(pair)) {
                figures.add(new Figure(results[i][2], Parity.Bound.EXACT));
                if (cell.tactic() == Tactic.values()[0]) {
                    // Prices may change with the candidate, and the numbers of units with them.
                    addChange(strong, results[i][0]);
                    addChange(weak, results[i][1]);
                }
            }
        }
        return new Spread(figures);
    }

    private static void addChange(List<String> counts, double count) {
        String text = Integer.toString((int) count);
        if (counts.isEmpty() || !counts.getLast().equals(text)) {
            counts.add(text);
        }
    }

    private String compare(Spread now, Spread candidate, Plan.Range target) {
        Spread last = candidate == null ? now : candidate;
        String text = candidate == null ? now.toString() : now + " → " + candidate;
        if (target == null) {
            return text;
        }
        figures++;
        inTargetNow += now.verdict(target).equals(OK) ? 1 : 0;
        inTargetCandidate += last.verdict(target).equals(OK) ? 1 : 0;
        return text + " " + last.verdict(target);
    }

    private record Figure(double value, Parity.Bound bound) {
        String verdict(Plan.Range target) {
            return switch (bound) {
                case EXACT -> value < target.from() ? LOW : value > target.to() ? HIGH : OK;
                case ABOVE -> value >= target.to() ? HIGH : UNKNOWN;
                case BELOW -> value <= target.from() ? LOW : UNKNOWN;
            };
        }

        @Override
        public String toString() {
            return switch (bound) {
                case EXACT -> "";
                case ABOVE -> ">";
                case BELOW -> "<";
            } + number(value);
        }
    }

    /** One figure over all tactics. */
    private record Spread(List<Figure> figures) {
        String verdict(Plan.Range target) {
            Set<String> verdicts = new HashSet<>();
            figures.forEach(figure -> verdicts.add(figure.verdict(target)));
            if (verdicts.size() == 1) {
                return verdicts.iterator().next();
            }
            // Two different answers stay different whatever the unknown one is.
            return verdicts.size() == 2 && verdicts.contains(UNKNOWN) ? UNKNOWN : MIXED;
        }

        @Override
        public String toString() {
            Comparator<Figure> byValue = Comparator.comparingDouble(Figure::value);
            String from = Collections.min(figures, byValue).toString();
            String to = Collections.max(figures, byValue).toString();
            return from.equals(to) ? to : from + "–" + to;
        }
    }
}
