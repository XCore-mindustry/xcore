package org.xcore.crucible;

import arc.math.Mathf;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.ctype.ContentType;
import mindustry.ctype.MappableContent;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.gen.Healthc;
import mindustry.gen.Teamc;
import mindustry.gen.Unit;
import mindustry.type.Item;
import mindustry.type.Liquid;
import mindustry.type.UnitType;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.blocks.defense.turrets.ContinuousLiquidTurret;
import mindustry.world.blocks.defense.turrets.ItemTurret;
import mindustry.world.blocks.defense.turrets.LiquidTurret;
import mindustry.world.blocks.defense.turrets.Turret;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static mindustry.Vars.tilesize;

/** Fights under one mode and one set of patches. */
public final class Arena {
    private static final int ORDER_INTERVAL = 30;
    /** Far more than a fight takes in which anything still happens. */
    private static final int TIME_LIMIT = 15 * 60 * 60;
    /** A fight without a scratch for this long is over: the sides cannot reach each other. */
    private static final int QUIET_LIMIT = 40 * 60;
    /** Room between the sides on top of the longest range, so nobody starts under fire. */
    private static final float GAP = 10 * tilesize;
    private static final float MARGIN = 20 * tilesize;
    private static final float UNIT_SPACING = 1.3f;
    private static final float JITTER = 4f;

    private final Engine engine;
    private final Mode mode;
    private final Patches patches;
    private final Map<String, Double> prices = new HashMap<>();

    public Arena(Engine engine, Mode mode, Patches patches) {
        this.engine = engine;
        this.mode = mode;
        this.patches = patches;
    }

    /** What one unit of this type costs with its upgrades. */
    public double unitPrice(String unit) {
        return prices.computeIfAbsent("unit " + unit, key -> {
            engine.open(mode, patches, Blocks.stone, 1, 1, 0);
            return Prices.of(unit(unit));
        });
    }

    public double blockPrice(String block) {
        return prices.computeIfAbsent("block " + block, key -> {
            engine.open(mode, patches, Blocks.stone, 1, 1, 0);
            return Prices.of(block(block));
        });
    }

    /** Map tiles a row of turrets takes up. */
    public int tiles(Turrets turrets) {
        engine.open(mode, patches, Blocks.stone, 1, 1, 0);
        int size = block(turrets.block()).size;
        return size * size * turrets.count();
    }

    /** Units against units. */
    public Battle duel(Squad attack, Squad defence, Tactic tactic, long seed) {
        // Content that patches add exists only once they are applied, so the field is measured first.
        engine.open(mode, patches, Blocks.stone, 1, 1, seed);
        UnitType attacker = unit(attack.unit());
        UnitType defender = unit(defence.unit());
        float reach = Math.max(attacker.maxRange, defender.maxRange);
        float left = blockSize(attacker, attack.count());
        float right = blockSize(defender, defence.count());
        float height = Math.max(left, right);
        openField(MARGIN * 2 + left + GAP + reach + right, height + MARGIN * 2, seed, attacker, defender);
        // The second opening made content that patches add anew.
        attacker = unit(attack.unit());
        defender = unit(defence.unit());

        float middle = MARGIN + height / 2f;
        float start = MARGIN + left / 2f;
        List<Unit> attackers = place(attacker, attack.count(), Engine.attackers(), start, middle, 0f, tactic);
        List<Unit> defenders = place(defender, defence.count(), Engine.defenders(),
                start + left / 2f + GAP + reach + right / 2f, middle, 180f, tactic);
        return fight(attackers, defenders, () -> {
            order(attackers, defenders);
            order(defenders, attackers);
        }, () -> {
        });
    }

    /** Units against a row of turrets that never run out of ammo, power or coolant. */
    public Battle siege(Squad attack, Turrets defence, Tactic tactic, long seed) {
        engine.open(mode, patches, Blocks.stone, 1, 1, seed);
        UnitType attacker = unit(attack.unit());
        Turret turret = turret(defence.block());
        float reach = Math.max(attacker.maxRange, turret.range);
        float left = blockSize(attacker, attack.count());
        int spacing = turret.size + 1;
        float height = Math.max(left, spacing * defence.count() * tilesize);
        openField(MARGIN * 2 + left + GAP + reach, height + MARGIN * 2, seed, attacker);
        // The second opening made content that patches add anew.
        attacker = unit(attack.unit());
        turret = turret(defence.block());

        float middle = MARGIN + height / 2f;
        int column = (int) ((MARGIN + left + GAP + reach) / tilesize);
        int row = (int) (middle / tilesize) - spacing * (defence.count() - 1) / 2;
        List<Building> turrets = new ArrayList<>();
        for (int i = 0; i < defence.count(); i++) {
            Tile tile = Vars.world.tile(column, row + i * spacing);
            tile.setBlock(turret, Engine.defenders(), 0);
            turrets.add(tile.build);
        }
        Supply supply = new Supply(defence, turret, turrets);
        List<Unit> attackers =
                place(attacker, attack.count(), Engine.attackers(), MARGIN + left / 2f, middle, 0f, tactic);
        return fight(attackers, turrets, () -> order(attackers, turrets), supply::refill);
    }

    private Battle fight(List<Unit> attackers, List<? extends Healthc> defenders, Runnable orders, Runnable supply) {
        float attackerStart = health(attackers);
        float defenderStart = health(defenders);
        float attackerHealth = attackerStart;
        float defenderHealth = defenderStart;
        int quietSince = 0;
        int tick = 0;
        while (tick < TIME_LIMIT && tick - quietSince < QUIET_LIMIT) {
            supply.run();
            if (tick % ORDER_INTERVAL == 0) {
                orders.run();
            }
            engine.tick();
            tick++;
            float attackerNow = health(attackers);
            float defenderNow = health(defenders);
            if (attackerNow != attackerHealth || defenderNow != defenderHealth) {
                quietSince = tick;
            }
            attackerHealth = attackerNow;
            defenderHealth = defenderNow;
            if (attackerHealth <= 0f || defenderHealth <= 0f) {
                break;
            }
        }
        return new Battle(Math.min(1f, attackerHealth / attackerStart),
                Math.min(1f, defenderHealth / defenderStart), tick / 60f);
    }

    private void openField(float width, float height, long seed, UnitType... units) {
        boolean swims = false;
        boolean walks = false;
        for (UnitType unit : units) {
            swims |= unit.naval && !unit.flying;
            walks |= !unit.naval && !unit.flying;
        }
        // Ships need water, and deep water drowns whoever walks.
        Block floor = !swims ? Blocks.stone : walks ? Blocks.water : Blocks.deepwater;
        engine.open(mode, patches, floor, Mathf.ceil(width / tilesize), Mathf.ceil(height / tilesize), seed);
    }

    private static List<Unit> place(UnitType type, int count, Team team, float x, float y, float rotation,
                                    Tactic tactic) {
        List<Unit> units = new ArrayList<>();
        int columns = columns(count);
        float spacing = type.hitSize * UNIT_SPACING;
        for (int i = 0; i < count; i++) {
            Unit unit = type.create(team);
            unit.set(x + (i % columns - (columns - 1) / 2f) * spacing + Mathf.range(JITTER),
                    y + (i / columns - (columns - 1) / 2f) * spacing + Mathf.range(JITTER));
            unit.rotation = rotation;
            unit.controller(new FieldAI(tactic));
            unit.add();
            units.add(unit);
        }
        return units;
    }

    private static int columns(int count) {
        return Mathf.ceil(Mathf.sqrt(count));
    }

    private static float blockSize(UnitType type, int count) {
        return columns(count) * type.hitSize * UNIT_SPACING;
    }

    /** Sends every unit to the enemy closest to it. */
    private static void order(List<Unit> units, List<? extends Healthc> enemies) {
        for (Unit unit : units) {
            if (!alive(unit)) {
                continue;
            }
            Healthc closest = null;
            for (Healthc enemy : enemies) {
                if (alive(enemy) && (closest == null || unit.dst2(enemy) < unit.dst2(closest))) {
                    closest = enemy;
                }
            }
            ((FieldAI) unit.controller()).advanceOn((Teamc) closest);
        }
    }

    private static boolean alive(Healthc entity) {
        return !entity.dead() && entity.isAdded();
    }

    private static float health(List<? extends Healthc> side) {
        float sum = 0;
        for (Healthc entity : side) {
            if (alive(entity)) {
                sum += Math.max(0f, entity.health()) + (entity instanceof Unit unit ? unit.shield : 0f);
            }
        }
        return sum;
    }

    static UnitType unit(String name) {
        return content(ContentType.unit, name);
    }

    static Block block(String name) {
        return content(ContentType.block, name);
    }

    static Turret turret(String name) {
        if (block(name) instanceof Turret turret) {
            return turret;
        }
        throw new IllegalArgumentException(name + " is not a turret");
    }

    private static <T extends MappableContent> T content(ContentType type, String name) {
        T content = Vars.content.getByName(type, name);
        if (content == null) {
            throw new IllegalArgumentException("No " + type + " called " + name);
        }
        return content;
    }

    /** Keeps turrets loaded, cooled and powered. */
    private static final class Supply {
        private static final int SOURCE_DISTANCE = 12;

        private final List<Building> turrets;
        private final Item item;
        private final List<Liquid> liquids = new ArrayList<>();

        Supply(Turrets row, Turret turret, List<Building> turrets) {
            this.turrets = turrets;
            Item ammo = row.ammo() == null ? null : Vars.content.item(row.ammo());
            if (row.ammo() != null && ammo == null) {
                liquids.add(content(ContentType.liquid, row.ammo()));
            }
            if (row.coolant() != null) {
                liquids.add(content(ContentType.liquid, row.coolant()));
            }
            item = ammo;
            Building first = turrets.getFirst();
            boolean needsAmmo = turret instanceof ItemTurret || turret instanceof LiquidTurret
                    || turret instanceof ContinuousLiquidTurret;
            if (needsAmmo && row.ammo() == null) {
                throw new IllegalArgumentException(row.block() + " needs ammo");
            }
            if (item != null && !first.acceptItem(null, item)) {
                throw new IllegalArgumentException(row.block() + " does not shoot " + row.ammo());
            }
            for (Liquid liquid : liquids) {
                if (!first.acceptLiquid(null, liquid)) {
                    throw new IllegalArgumentException(row.block() + " does not take " + liquid.name);
                }
            }
            if (turret.consPower != null) {
                connect();
            }
        }

        private void connect() {
            Building first = turrets.getFirst();
            Tile tile = Vars.world.tile(first.tile.x + SOURCE_DISTANCE, first.tile.y);
            tile.setBlock(Blocks.powerSource, Engine.defenders(), 0);
            Building source = tile.build;
            source.health = Float.MAX_VALUE;
            for (Building turret : turrets) {
                source.power.links.addUnique(turret.pos());
                turret.power.links.addUnique(source.pos());
                source.power.graph.addGraph(turret.power.graph);
            }
        }

        void refill() {
            for (Building turret : turrets) {
                if (!turret.isValid()) {
                    continue;
                }
                while (item != null && turret.acceptItem(null, item)) {
                    int before = ((ItemTurret.ItemTurretBuild) turret).totalAmmo;
                    turret.handleItem(null, item);
                    if (((ItemTurret.ItemTurretBuild) turret).totalAmmo == before) {
                        throw new IllegalArgumentException(turret.block.name + " gets no shots from " + item.name);
                    }
                }
                for (Liquid liquid : liquids) {
                    float room = turret.block.liquidCapacity - turret.liquids.get(liquid);
                    if (room > 0f) {
                        turret.handleLiquid(null, liquid, room);
                    }
                }
            }
        }
    }
}
