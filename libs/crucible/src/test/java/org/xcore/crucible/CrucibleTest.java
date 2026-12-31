package org.xcore.crucible;

import mindustry.content.UnitTypes;
import mindustry.type.UnitType;
import org.junit.jupiter.api.Test;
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
}
