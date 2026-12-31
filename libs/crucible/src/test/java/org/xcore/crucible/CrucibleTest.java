package org.xcore.crucible;

import mindustry.content.UnitTypes;
import mindustry.type.UnitType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CrucibleTest {
    private static final String PLAN = """
            {
              seeds: 1
              siege: {
                units: [minke, zenith]
                turrets: [
                  {block: ripple, ammo: graphite, count: 2}
                  {block: salvo, ammo: graphite, coolant: water, count: 1}
                ]
                parity: [1.1, 1.6]
              }
              duels: {budget: 1500, pairs: [[bryde, minke]], left: [0.1, 0.4]}
            }
            """;
    private static final String RIPPLE = """
            block.ripple.targetAir: true
            block.ripple.ammoTypes.graphite.collidesAir: true
            """;

    @TempDir
    Path folder;

    private String write(String name, String text) throws IOException {
        return Files.writeString(folder.resolve(name), text).toString();
    }

    private String report(int jobs, String candidate) throws IOException {
        Path out = folder.resolve("out/report-" + jobs + ".md");
        int code = Crucible.run(new String[] {
            "--mode", FlyingShips.class.getName(), "--plan", write("plan.hjson", PLAN),
            "--candidate", candidate, "--out", out.toString(), "--jobs", Integer.toString(jobs)});
        assertThat(code).isEqualTo(Crucible.OK);
        return Files.readString(out);
    }

    @Test
    void theReportDoesNotDependOnTheNumberOfProcesses() throws IOException {
        // Silicon and the other ammo would be reported as misses, so they are patched as well.
        StringBuilder patch = new StringBuilder(RIPPLE);
        for (String ammo : new String[] {"silicon", "pyratite", "blast-compound", "plastanium"}) {
            patch.append("block.ripple.ammoTypes.").append(ammo).append(".collidesAir: true\n");
        }
        String candidate = write("candidate.hjson", patch.toString());
        String one = report(1, candidate);

        assertThat(report(3, candidate)).isEqualTo(one);
        assertThat(one).contains("# Crucible: FlyingShips", "| minke | 100 | 200 |", "| ripple/graphite x2 |",
                "| salvo/graphite+water x1 |", "| bryde x4 | minke x11 |", "with the candidate");
    }

    @Test
    void theGameIsThereBeforeTheMode() throws IOException {
        // Another process, as the engine of this one may have started long ago.
        Setup setup = new Setup(TakesUnitsAtOnce.class.getName(), Path.of(write("plan.hjson", PLAN)), null, null);

        double[][] results = Workers.play(setup, 1, 1);
        assertThat(results[0][0]).isPositive();
    }

    /** Fails like plugin code that lists units in a static field would, only aloud. */
    public static final class TakesUnitsAtOnce implements Mode {
        private static final List<UnitType> UNITS = List.of(UnitTypes.minke);

        @Override
        public void enter() {
            UNITS.forEach(unit -> unit.flying = true);
        }

        @Override
        public void exit() {
            UNITS.forEach(unit -> unit.flying = false);
        }
    }

    @Test
    void mistakesInAPatchStopTheFights() throws IOException {
        Path out = folder.resolve("report.md");
        int code = Crucible.run(new String[] {
            "--plan", write("plan.hjson", PLAN), "--candidate", write("candidate.hjson", RIPPLE),
            "--out", out.toString()});

        assertThat(code).isEqualTo(Crucible.BAD_PATCHES);
        assertThat(Files.readString(out)).contains("silicon passes through them").doesNotContain("## Siege");
    }

    @Test
    void aWorkerThatFailsFailsTheRun() throws IOException {
        String plan = write("plan.hjson", PLAN.replace("zenith", "zenit"));

        assertThatThrownBy(() -> Crucible.run(new String[] {"--plan", plan, "--jobs", "2"}))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aPlanWithAnUnknownKeyIsRefused() {
        assertThatThrownBy(() -> Plan.parse("{sieges: {}}")).hasMessageContaining("plan has no sieges");
        assertThatThrownBy(() -> Plan.parse("{siege: {units: [], turrets: [], parity: [2, 1]}}"))
                .hasMessageContaining("wrong way round");
        assertThat(Plan.parse("{}").siege().units()).isEmpty();
    }

    @Test
    void unknownOptionsAreRefused() {
        assertThatThrownBy(() -> Crucible.run(new String[] {"--patch", "x"})).hasMessage("Unknown option --patch");
        assertThatThrownBy(() -> Crucible.run(new String[] {"--jobs", "2"})).hasMessage("--plan is required");
    }

    @Test
    void boundsOnlyCountWhenTheySettleTheVerdict() {
        Plan plan = Plan.parse("""
                {siege: {units: [a, b, c, d], turrets: [{block: t, ammo: x}], parity: [1.1, 1.6]}}""");
        Setup setup = new Setup("m", Path.of("p"), null, null);
        List<Cell> cells = Cell.of(plan, false);
        double exact = Parity.Bound.EXACT.ordinal();
        double above = Parity.Bound.ABOVE.ordinal();
        double below = Parity.Bound.BELOW.ordinal();
        double[][] figures = {{1, below, 7.3, 1}, {1, below, 1.1, 1}, {9, above, 0.7, 1}, {9, exact, 1.3, 1}};
        double[][] results = cells.stream().map(cell -> figures["abcd".indexOf(((Cell.Siege) cell).unit())])
                .toArray(double[][]::new);

        assertThat(new Report(setup, plan, cells, results).fights()).contains(
                "| <7.30 *unknown* | <1.10 **low** | >0.70 *unknown* | 1.30 ok |", "Now 1 of 4.");
    }

    @Test
    void sidesOfADuelCostNearlyTheSame() {
        Arena arena = new Arena(Engine.get(), new FlyingShips(), Patches.none("now"));
        double[] duel = new Cell.Duel(false, new Plan.Pair("minke", "sei"), 1500, Tactic.ATTACK).play(arena, 1);
        assertThat(duel[1] * arena.unitPrice("sei") / (duel[0] * arena.unitPrice("minke"))).isBetween(0.95, 1.05);
    }

    @Test
    void bothSidesOfADuelReachTheBudget() {
        Arena arena = new Arena(Engine.get(), new FlyingShips(), Patches.none("now"));
        double price = arena.unitPrice("minke");
        double[] duel = new Cell.Duel(false, new Plan.Pair("minke", "minke"), 1.4 * price, Tactic.ATTACK)
                .play(arena, 1);
        assertThat(duel).startsWith(2, 2);
    }

    @Test
    void mistakesInThePatchesInForceAreReportedWithTheFights() throws IOException {
        Path out = folder.resolve("report.md");
        int code = Crucible.run(new String[] {
            "--plan", write("plan.hjson", "{duels: {budget: 100, pairs: [[dagger, flare]], left: [0, 1]}, seeds: 1}"),
            "--now", write("now.hjson", "block.ripple.ammo: 1"), "--candidate", write("candidate.hjson", ""),
            "--out", out.toString(), "--jobs", "1"});

        assertThat(code).isEqualTo(Crucible.OK);
        assertThat(Files.readString(out)).contains("No problems.", "in force now have mistakes", "'ammo'", "## Duels");
    }

    @Test
    void aPathThatLooksLikeNoneReachesTheWorkers() {
        Setup setup = new Setup("m", Path.of("plan"), Path.of("-"), null);
        Setup copy = Setup.fromArguments(setup.toArguments().toArray(String[]::new));
        assertThat(copy.base()).isEqualTo(Path.of("-").toAbsolutePath());
        assertThat(copy.candidate()).isNull();
    }

    @Test
    @Timeout(60)
    void aFailureDoesNotWaitForTheLimitOfOtherCells() throws IOException {
        String plan = write("plan.hjson", """
                {seeds: 10, duels: {budget: 3000, pairs: [[dagger, dagger], [dagger, daggerr]], left: [0, 1]}}""");

        assertThatThrownBy(() -> Crucible.run(new String[] {"--plan", plan, "--jobs", "2"}))
                .isInstanceOf(IllegalStateException.class);
    }
}
