package org.xcore.crucible;

import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.entities.bullet.BulletType;
import mindustry.type.UnitType;
import mindustry.type.Weapon;
import mindustry.type.weapons.PointDefenseWeapon;
import mindustry.world.Block;
import mindustry.world.blocks.defense.turrets.ContinuousLiquidTurret;
import mindustry.world.blocks.defense.turrets.ContinuousTurret;
import mindustry.world.blocks.defense.turrets.ItemTurret;
import mindustry.world.blocks.defense.turrets.LiquidTurret;
import mindustry.world.blocks.defense.turrets.PowerTurret;
import mindustry.world.blocks.defense.turrets.Turret;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What can be told about patches and a mode without a fight.
 *
 * @param problems mistakes in the patches; the engine only logs them and plays without those lines
 * @param moved    units the mode took off the ground or put on it
 * @param shifts   how much damage reaches those units now, for weapons where that changed
 */
public record Audit(List<String> problems, List<String> moved, List<Shift> shifts) {
    /** Estimated damage per second against the moved units, in vanilla and under the mode and patches. */
    public record Shift(String attacker, double vanilla, double now) {
    }

    private record Reach(double air, double ground) {
        double at(boolean flying) {
            return flying ? air : ground;
        }
    }

    private record Snapshot(List<String> problems, Map<String, Boolean> flying, Map<String, Reach> reach,
                            List<String> misses) {
    }

    /** @param attackers names of the units and turrets to report shifts for */
    static Audit of(Engine engine, Mode mode, Patches patches, Collection<String> attackers) {
        Snapshot vanilla = snapshot(engine, new Mode.Vanilla(), Patches.none("vanilla"));
        Snapshot now = snapshot(engine, mode, patches);

        List<String> problems = new ArrayList<>(now.problems());
        for (String miss : now.misses()) {
            // The game has a few such turrets of its own; those are not the patch's doing.
            if (!vanilla.misses().contains(miss)) {
                problems.add(miss);
            }
        }

        List<String> moved = new ArrayList<>();
        now.flying().forEach((unit, flying) -> {
            Boolean before = vanilla.flying().get(unit);
            if (before != null && !before.equals(flying)) {
                moved.add(unit);
            }
        });

        List<Shift> shifts = new ArrayList<>();
        if (!moved.isEmpty()) {
            boolean flying = now.flying().get(moved.getFirst());
            now.reach().forEach((attacker, reach) -> {
                Reach before = vanilla.reach().get(attacker);
                if (before == null || !(attackers.contains(attacker) || moved.contains(attacker))) {
                    return;
                }
                Shift shift = new Shift(attacker, before.at(!flying), reach.at(flying));
                if (Math.abs(shift.vanilla() - shift.now()) >= 1) {
                    shifts.add(shift);
                }
            });
        }
        return new Audit(List.copyOf(problems), List.copyOf(moved), List.copyOf(shifts));
    }

    private static Snapshot snapshot(Engine engine, Mode mode, Patches patches) {
        List<String> problems = engine.open(mode, patches, Blocks.stone, 1, 1, 0);
        Map<String, Boolean> flying = new LinkedHashMap<>();
        Map<String, Reach> reach = new LinkedHashMap<>();
        List<String> misses = new ArrayList<>();
        for (UnitType unit : Vars.content.units()) {
            flying.put(unit.name, unit.flying);
            double air = 0;
            double ground = 0;
            for (Weapon weapon : unit.weapons) {
                if (weapon.bullet == null || weapon.noAttack || weapon instanceof PointDefenseWeapon) {
                    continue;
                }
                air += weapon.bullet.collidesAir ? weapon.dps() : 0;
                ground += weapon.bullet.collidesGround ? weapon.dps() : 0;
            }
            if (!unit.weapons.isEmpty()) {
                reach.put(unit.name, new Reach(air, ground));
            }
        }
        for (Block block : Vars.content.blocks()) {
            if (block instanceof Turret turret) {
                examine(turret, reach, misses);
            }
        }
        return new Snapshot(problems, flying, reach, misses);
    }

    private static void examine(Turret turret, Map<String, Reach> reach, List<String> misses) {
        double air = 0;
        double ground = 0;
        for (Map.Entry<String, BulletType> ammo : ammo(turret).entrySet()) {
            BulletType bullet = ammo.getValue();
            double dps = bullet.estimateDPS() * turret.shoot.shots * 60 / turret.reload * bullet.reloadMultiplier;
            if (turret.targetAir && bullet.collidesAir) {
                air = Math.max(air, dps);
            }
            if (turret.targetGround && bullet.collidesGround) {
                ground = Math.max(ground, dps);
            }
            if (turret instanceof ItemTurret && bullet.ammoMultiplier < 1f) {
                misses.add(turret.name + " gets no shots from " + ammo.getKey() + ": ammoMultiplier is below 1");
            }
            String shot = ammo.getKey().isEmpty() ? "its shots pass" : ammo.getKey() + " passes";
            if (turret.targetAir && !bullet.collidesAir) {
                misses.add(turret.name + " aims at air units, but " + shot + " through them (collidesAir)");
            }
            if (turret.targetGround && !bullet.collidesGround) {
                misses.add(turret.name + " aims at ground units, but " + shot + " through them (collidesGround)");
            }
        }
        reach.put(turret.name, new Reach(air, ground));
    }

    private static Map<String, BulletType> ammo(Turret turret) {
        Map<String, BulletType> ammo = new LinkedHashMap<>();
        switch (turret) {
            case ItemTurret items -> items.ammoTypes.each((item, bullet) -> ammo.put(item.name, bullet));
            case LiquidTurret liquids -> liquids.ammoTypes.each((liquid, bullet) -> ammo.put(liquid.name, bullet));
            case PowerTurret power -> ammo.put("", power.shootType);
            case ContinuousLiquidTurret liquids ->
                    liquids.ammoTypes.each((liquid, bullet) -> ammo.put(liquid.name, bullet));
            case ContinuousTurret continuous -> ammo.put("", continuous.shootType);
            default -> {
            }
        }
        return ammo;
    }
}
