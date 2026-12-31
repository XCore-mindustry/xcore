package org.xcore.crucible;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AuditTest {
    private static Audit audit(Mode mode, String... patches) {
        return Audit.of(Engine.get(), mode, Patches.of("patch", patches), List.of("ripple", "zenith"));
    }

    @Test
    void vanillaHasNothingToReport() {
        assertThat(audit(new Mode.Vanilla())).isEqualTo(new Audit(List.of(), List.of(), List.of()));
    }

    @Test
    void aMisspelledFieldIsAProblem() {
        assertThat(audit(new Mode.Vanilla(), "block.ripple.ammo.graphite.collidesAir: true").problems())
                .anyMatch(problem -> problem.contains("Unknown field: 'ammo'"));
    }

    @Test
    void aTurretThatAimsAtWhatItCannotHitIsAProblem() {
        List<String> problems = audit(new Mode.Vanilla(),
                "block.ripple.targetAir: true\nblock.ripple.ammoTypes.graphite.collidesAir: true").problems();

        assertThat(problems).contains("ripple aims at air units, but silicon passes through them (collidesAir)");
        assertThat(problems).noneMatch(problem -> problem.contains("graphite"));
    }

    @Test
    void takingShipsOffTheWaterShiftsDamage() {
        Audit audit = audit(new FlyingShips());

        assertThat(audit.problems()).isEmpty();
        assertThat(audit.moved()).hasSize(10).contains("minke", "omura");
        Audit.Shift minke = shift(audit, "minke");
        assertThat(minke.now()).isGreaterThan(minke.vanilla() * 1.5);
        Audit.Shift bryde = shift(audit, "bryde");
        assertThat(bryde.now()).isLessThan(bryde.vanilla());
        assertThat(shift(audit, "ripple").now()).isZero();
    }

    private static Audit.Shift shift(Audit audit, String attacker) {
        return audit.shifts().stream().filter(s -> s.attacker().equals(attacker)).findFirst().orElseThrow();
    }

    @Test
    void damageFollowsPatchesToBullets() {
        String weaker = "unit.minke.weapons.0.bullet.splashDamage: 1\nunit.minke.weapons.1.bullet.splashDamage: 1";
        assertThat(minke(Patches.none("now")).now()).isGreaterThan(5 * minke(Patches.of("weaker", weaker)).now());
    }

    private static Audit.Shift minke(Patches patches) {
        return Audit.of(Engine.get(), new FlyingShips(), patches, List.of("minke")).shifts().stream()
                .filter(shift -> shift.attacker().equals("minke")).findFirst().orElseThrow();
    }

    @Test
    void ammoThatGivesNoShotsIsAProblem() {
        Patches patches = Patches.of("test", "block.salvo.ammoTypes.graphite.ammoMultiplier: 0.5");
        assertThat(Audit.of(Engine.get(), new Mode.Vanilla(), patches, List.of()).problems())
                .containsExactly("salvo gets no shots from graphite: ammoMultiplier is below 1");
    }
}
