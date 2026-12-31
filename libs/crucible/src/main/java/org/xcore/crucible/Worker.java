package org.xcore.crucible;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.StringJoiner;

/** A process of its own for one engine. Reads cell numbers, one a line, and answers with results. */
final class Worker {
    private Worker() {
    }

    public static void main(String[] args) throws IOException {
        PrintStream answers = System.out;
        // The engine logs to standard output, which carries the answers here.
        System.setOut(System.err);

        Setup setup = Setup.fromArguments(args);
        Player player = new Player(setup);
        BufferedReader numbers = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        for (String line = numbers.readLine(); line != null; line = numbers.readLine()) {
            StringJoiner answer = new StringJoiner(" ");
            for (double value : player.play(Integer.parseInt(line))) {
                answer.add(Double.toString(value));
            }
            answers.println(answer);
            answers.flush();
        }
        System.exit(0);
    }

    /** Plays cells of a setup on the engine of this process. */
    static final class Player {
        private final Plan plan;
        private final List<Cell> cells;
        private final Arena base;
        private final Arena candidate;

        Player(Setup setup) {
            Mode mode = setup.newMode();
            plan = setup.readPlan();
            cells = Cell.of(plan, setup.candidate() != null);
            base = new Arena(Engine.get(), mode, setup.basePatches());
            candidate = setup.candidate() == null ? null
                    : new Arena(Engine.get(), mode, setup.candidatePatches());
        }

        double[] play(int number) {
            Cell cell = cells.get(number);
            return cell.play(cell.candidate() ? candidate : base, plan.seeds());
        }
    }
}
