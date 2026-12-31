package org.xcore.crucible;

import mindustry.content.Blocks;
import mindustry.content.UnitTypes;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ArenaTest {
    private static final Patches VANILLA = Patches.none("vanilla");
    private static final Turrets RIPPLES = new Turrets("ripple", "graphite", 4);

    private final Engine engine = Engine.get();

    private Arena arena(Mode mode, String... patches) {
        return new Arena(engine, mode, patches.length == 0 ? VANILLA : Patches.of("patch", patches));
    }

    @Test
    void sameSeedGivesTheSameFightWhateverWasFoughtBefore() {
        Arena arena = arena(new FlyingShips());
        Squad minke = new Squad("minke", 8);
        Squad bryde = new Squad("bryde", 6);

        Battle first = arena.duel(minke, bryde, Tactic.ATTACK, 7);
        arena.siege(new Squad("zenith", 5), new Turrets("cyclone", "metaglass", 2), Tactic.CLOSE, 3);
        arena(new Mode.Vanilla()).duel(new Squad("dagger", 5), new Squad("nova", 5), Tactic.FAR, 1);

        assertThat(arena.duel(minke, bryde, Tactic.ATTACK, 7)).isEqualTo(first);
        assertThat(arena.duel(minke, bryde, Tactic.ATTACK, 8)).isNotEqualTo(first);
    }

    @ParameterizedTest
    @EnumSource(Tactic.class)
    void minkeBeatsBrydeOnlyBecauseShipsFly(Tactic tactic) {
        Squad minke = new Squad("minke", 17);
        Squad bryde = new Squad("bryde", 6);

        assertThat(arena(new FlyingShips()).duel(minke, bryde, tactic, 1).attackersWon()).isTrue();
        assertThat(arena(new Mode.Vanilla()).duel(minke, bryde, tactic, 1).attackersWon()).isFalse();
    }

    @Test
    void rippleHitsFlyersOnlyWithBothFlags() {
        Squad zenith = new Squad("zenith", 2);
        String aims = "block.ripple.targetAir: true";
        String hits = aims + "\nblock.ripple.ammoTypes.graphite.collidesAir: true";

        assertThat(arena(new Mode.Vanilla()).siege(zenith, RIPPLES, Tactic.ATTACK, 1).attackerLeft()).isEqualTo(1f);
        assertThat(arena(new Mode.Vanilla(), aims).siege(zenith, RIPPLES, Tactic.ATTACK, 1).attackerLeft()).isEqualTo(1f);
        assertThat(arena(new Mode.Vanilla(), hits).siege(zenith, RIPPLES, Tactic.ATTACK, 1).attackersWon()).isFalse();
    }

    @Test
    void groundUnitsWalkUpToTurretsAndFightRepeatably() {
        Arena arena = arena(new Mode.Vanilla());
        Battle battle = arena.siege(new Squad("fortress", 6), new Turrets("duo", "copper", 2), Tactic.ATTACK, 1);

        assertThat(battle.attackersWon()).isTrue();
        assertThat(arena.siege(new Squad("fortress", 6), new Turrets("duo", "copper", 2), Tactic.ATTACK, 1))
                .isEqualTo(battle);
    }

    @Test
    void powerAndLiquidTurretsShoot() {
        Arena arena = arena(new Mode.Vanilla());
        for (Turrets turrets : new Turrets[] {
                new Turrets("lancer", null, 4),
                new Turrets("arc", null, 4),
                new Turrets("meltdown", "water", 1),
                new Turrets("wave", "slag", 6)}) {
            Battle battle = arena.siege(new Squad("dagger", 2), turrets, Tactic.CLOSE, 1);
            assertThat(battle.attackerLeft()).as("%s", turrets).isLessThan(1f);
        }
    }

    @Test
    void coolantMakesTurretsStronger() {
        Arena arena = arena(new Mode.Vanilla());
        Squad zeniths = new Squad("zenith", 6);
        Battle dry = arena.siege(zeniths, new Turrets("salvo", "graphite", 3), Tactic.ATTACK, 1);
        Battle cooled = arena.siege(zeniths, new Turrets("salvo", "graphite", "cryofluid", 3), Tactic.ATTACK, 1);

        assertThat(cooled.margin()).isLessThan(dry.margin());
    }

    @Test
    void closingTakesPatchesAndTheModeBack() {
        float health = 270f;
        engine.open(new FlyingShips(), Patches.of("patch", "unit.retusa.health: 200"), Blocks.stone, 1, 1, 0);
        assertThat(UnitTypes.retusa.health).isEqualTo(200f);
        assertThat(UnitTypes.retusa.flying).isTrue();

        engine.close();
        assertThat(UnitTypes.retusa.health).isEqualTo(health);
        assertThat(UnitTypes.retusa.flying).isFalse();
    }

    @Test
    void pricesFollowThePatchAndCountUpgrades() {
        Arena vanilla = arena(new Mode.Vanilla());
        Arena dearer = arena(new Mode.Vanilla(), "block.cyclone.requirements: [copper/400, titanium/250, plastanium/160]");

        assertThat(dearer.blockPrice("cyclone")).isEqualTo(2 * vanilla.blockPrice("cyclone"));
        assertThat(vanilla.unitPrice("bryde")).isGreaterThan(vanilla.unitPrice("minke"));
        assertThat(vanilla.unitPrice("minke")).isGreaterThan(vanilla.unitPrice("risso"));
    }

    @Test
    void namesThatDoNotExistAreReported() {
        Arena arena = arena(new Mode.Vanilla());
        assertThatThrownBy(() -> arena.unitPrice("minkey")).hasMessageContaining("No unit called minkey");
        assertThatThrownBy(() -> arena.siege(new Squad("flare", 1), new Turrets("ripple", "sand", 1), Tactic.ATTACK, 1))
                .hasMessage("ripple does not shoot sand");
        assertThatThrownBy(() -> arena.siege(new Squad("flare", 1), new Turrets("router", null, 1), Tactic.ATTACK, 1))
                .hasMessage("router is not a turret");
    }

    @Test
    void parityIsTheSmallestFleetThatWins() {
        Arena arena = arena(new FlyingShips());
        Turrets salvos = new Turrets("salvo", "graphite", 2);
        Parity parity = Parity.find(arena, "minke", salvos, Tactic.ATTACK, 1);

        assertThat(parity.bound()).isEqualTo(Parity.Bound.EXACT);
        assertThat(arena.siege(new Squad("minke", parity.units()), salvos, Tactic.ATTACK, 1).attackersWon()).isTrue();
        assertThat(arena.siege(new Squad("minke", parity.units() - 1), salvos, Tactic.ATTACK, 1).attackersWon()).isFalse();
        double unitsPerRow = 2 * arena.blockPrice("salvo") / arena.unitPrice("minke");
        assertThat(parity.costRatio() * unitsPerRow).isBetween(parity.units() - 1.0, (double) parity.units());
    }

    @Test
    void aSingleWinnerOrARowThatHoldsOnlyGivesABound() {
        Arena arena = arena(new FlyingShips());
        Turrets salvos = new Turrets("salvo", "graphite", 2);
        assertThat(Parity.find(arena, "omura", salvos, Tactic.ATTACK, 1).bound()).isEqualTo(Parity.Bound.BELOW);
        assertThat(Parity.find(arena, "dagger", new Turrets("cyclone", "metaglass", 8), Tactic.ATTACK, 1).bound())
                .isEqualTo(Parity.Bound.ABOVE);
    }

    @Test
    void lightningDoesNotDependOnEarlierFights() {
        Arena arena = arena(new Mode.Vanilla());
        Squad pulsars = new Squad("pulsar", 6);
        Turrets arcs = new Turrets("arc", null, 4);
        Battle first = arena.siege(pulsars, arcs, Tactic.CLOSE, 1);
        arena.siege(pulsars, arcs, Tactic.CLOSE, 2);

        assertThat(arena.siege(pulsars, arcs, Tactic.CLOSE, 1)).isEqualTo(first);
    }

    @Test
    void crawlersReachTheirTargetWithAnyTactic() {
        Arena arena = arena(new Mode.Vanilla());
        for (Tactic tactic : Tactic.values()) {
            assertThat(arena.siege(new Squad("crawler", 8), new Turrets("duo", "copper", 1), tactic, 1).attackersWon())
                    .as("%s", tactic).isTrue();
        }
    }

    @Test
    void rulesChangePrices() {
        Patches none = Patches.none("test");
        Patches dear = none.withRules("{unitCostMultiplier: 2, buildCostMultiplier: 3}");
        Arena vanilla = new Arena(engine, new Mode.Vanilla(), none);
        Arena dearer = new Arena(engine, new Mode.Vanilla(), dear);
        assertThat(dearer.unitPrice("minke")).isEqualTo(2 * vanilla.unitPrice("minke"));
        assertThat(dearer.blockPrice("ripple")).isEqualTo(3 * vanilla.blockPrice("ripple"));

        Arena free = new Arena(engine, new Mode.Vanilla(), none.withRules("unitCostMultiplier: 0"));
        assertThatThrownBy(() -> free.unitPrice("dagger")).hasMessage("dagger has no price: the rules make it free");
    }

    @Test
    void turretsWithoutUsableAmmoAreRefused() {
        assertThatThrownBy(() -> arena(new Mode.Vanilla())
                .siege(new Squad("flare", 1), new Turrets("ripple", null, 1), Tactic.ATTACK, 1))
                .hasMessage("ripple needs ammo");
        assertThatThrownBy(() -> arena(new Mode.Vanilla(), "block.salvo.ammoTypes.graphite.ammoMultiplier: 0.5")
                .siege(new Squad("flare", 1), new Turrets("salvo", "graphite", 1), Tactic.ATTACK, 1))
                .hasMessage("salvo gets no shots from graphite");
    }
}
