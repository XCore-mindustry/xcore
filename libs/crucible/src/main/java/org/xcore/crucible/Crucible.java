package org.xcore.crucible;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Tests balance patches from the command line. */
public final class Crucible {
    static final int OK = 0;
    static final int BAD_PATCHES = 1;
    static final int FAILED = 2;

    private static final Set<String> OPTIONS =
            Set.of("--mode", "--plan", "--now", "--candidate", "--out", "--jobs", "--fights");
    private static final String USAGE = """
            Fights balance patches out in the real Mindustry engine.

              --plan FILE       what to fight and the figures to reach (required)
              --mode CLASS      the game mode, a class that implements Mode (default: vanilla)
              --now PATH        patches in force now (default: none): a copy of the server's config
                                folder with rules.hjson and assets, a folder of patches, or one patch
              --candidate PATH  the same for what to compare with it; the full set, not an addition
              --out FILE        where to write the Markdown report (default: only print it)
              --jobs N          processes to use (default: one per processor)
              --fights no       only check the patches, which takes seconds

            Exit code: 0 done, 1 the patches have mistakes, 2 Crucible could not run.
            """;

    private Crucible() {
    }

    public static void main(String[] args) {
        int code;
        try {
            code = run(args);
        } catch (IllegalArgumentException | IllegalStateException | IOException e) {
            System.err.println("Crucible: " + e.getMessage());
            code = FAILED;
        } catch (RuntimeException e) {
            // Without this Java would exit with 1, which blames the patches.
            e.printStackTrace();
            code = FAILED;
        }
        System.exit(code);
    }

    static int run(String[] args) throws IOException {
        if (args.length == 0) {
            System.out.print(USAGE);
            return FAILED;
        }
        Map<String, String> options = options(args);
        if (!options.containsKey("--plan")) {
            throw new IllegalArgumentException("--plan is required");
        }
        Setup setup = new Setup(options.getOrDefault("--mode", Mode.Vanilla.class.getName()),
                Path.of(options.get("--plan")), path(options, "--now"), path(options, "--candidate"));
        Plan plan = setup.readPlan();
        Mode mode = setup.newMode();
        Patches tested = setup.candidate() == null ? setup.basePatches() : setup.candidatePatches();

        Audit audit = Audit.of(Engine.get(), mode, tested, plan.participants());
        List<String> inForce = setup.candidate() == null ? List.of()
                : Audit.of(Engine.get(), mode, setup.basePatches(), plan.participants()).problems();
        StringBuilder report = new StringBuilder(Report.audit(mode.name(), audit, inForce));
        // Figures of a patch that is only half in force would mislead.
        boolean sound = audit.problems().isEmpty();
        if (sound && !options.getOrDefault("--fights", "yes").equals("no")) {
            List<Cell> cells = Cell.of(plan, setup.candidate() != null);
            double[][] results = Workers.play(setup, cells.size(), jobs(options));
            report.append(new Report(setup, plan, cells, results).fights());
        }
        System.out.print(report);
        if (options.containsKey("--out")) {
            Path out = Path.of(options.get("--out"));
            if (out.toAbsolutePath().getParent() != null) {
                Files.createDirectories(out.toAbsolutePath().getParent());
            }
            Files.writeString(out, report);
        }
        return sound ? OK : BAD_PATCHES;
    }

    private static Map<String, String> options(String[] args) {
        Map<String, String> options = new HashMap<>();
        for (int i = 0; i < args.length; i += 2) {
            if (!OPTIONS.contains(args[i])) {
                throw new IllegalArgumentException("Unknown option " + args[i]);
            }
            if (i + 1 == args.length) {
                throw new IllegalArgumentException(args[i] + " needs a value");
            }
            options.put(args[i], args[i + 1]);
        }
        return options;
    }

    private static Path path(Map<String, String> options, String name) {
        return options.containsKey(name) ? Path.of(options.get(name)) : null;
    }

    private static int jobs(Map<String, String> options) {
        String jobs = options.get("--jobs");
        return jobs == null ? Runtime.getRuntime().availableProcessors() : Math.max(1, Integer.parseInt(jobs));
    }
}
