package org.xcore.crucible;

import arc.util.serialization.Jval;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * What a mode wants to know about its balance, and the figures it is meant to have.
 *
 * @param seeds fights per figure and tactic
 */
public record Plan(int seeds, Siege siege, Duels duels) {
    /** Bounds a figure should stay within. */
    public record Range(double from, double to) {
        public Range {
            if (from > to) {
                throw new IllegalArgumentException("[" + from + ", " + to + "] is the wrong way round");
            }
        }

        @Override
        public String toString() {
            return Report.number(from) + "–" + Report.number(to);
        }
    }

    /** Every unit against every row of turrets. {@code parity} bounds {@link Parity#costRatio()}. */
    public record Siege(List<String> units, List<Turrets> turrets, Range parity) {
    }

    /**
     * Pairs of units that fight at equal price.
     *
     * @param budget price of each side at least; it grows until whole units cost nearly the same on both
     * @param left   share of its health the unit meant to win should have left
     */
    public record Duels(double budget, List<Pair> pairs, Range left) {
    }

    /** @param strong the unit that is meant to win */
    public record Pair(String strong, String weak) {
    }

    private static final Siege NO_SIEGE = new Siege(List.of(), List.of(), new Range(0, 0));
    private static final Duels NO_DUELS = new Duels(0, List.of(), new Range(0, 0));

    public static Plan read(Path file) {
        try {
            return parse(Files.readString(file));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException(file + ": " + e.getMessage(), e);
        }
    }

    static Plan parse(String text) {
        Jval root = Jval.read(text);
        known(root, "plan", "seeds", "siege", "duels");
        int seeds = root.getInt("seeds", 4);
        if (seeds < 1) {
            throw new IllegalArgumentException("seeds must be at least 1");
        }
        return new Plan(seeds,
                root.has("siege") ? siege(root.get("siege")) : NO_SIEGE,
                root.has("duels") ? duels(root.get("duels")) : NO_DUELS);
    }

    private static Siege siege(Jval json) {
        known(json, "siege", "units", "turrets", "parity");
        List<String> units = new ArrayList<>();
        array(json, "siege", "units").each(unit -> units.add(unit.asString()));
        List<Turrets> turrets = new ArrayList<>();
        for (Jval row : array(json, "siege", "turrets")) {
            known(row, "turrets", "block", "ammo", "coolant", "count");
            turrets.add(new Turrets(need(row, "turrets", "block").asString(), row.getString("ammo", null),
                    row.getString("coolant", null), row.getInt("count", 1)));
        }
        return new Siege(List.copyOf(units), List.copyOf(turrets), range(json, "siege", "parity"));
    }

    private static Duels duels(Jval json) {
        known(json, "duels", "budget", "pairs", "left");
        List<Pair> pairs = new ArrayList<>();
        for (Jval pair : array(json, "duels", "pairs")) {
            if (!pair.isArray() || pair.asArray().size != 2) {
                throw new IllegalArgumentException("duels.pairs needs [strong, weak] pairs, got " + pair);
            }
            pairs.add(new Pair(pair.asArray().get(0).asString(), pair.asArray().get(1).asString()));
        }
        double budget = need(json, "duels", "budget").asDouble();
        return new Duels(budget, List.copyOf(pairs), range(json, "duels", "left"));
    }

    private static Range range(Jval json, String where, String key) {
        Jval.JsonArray bounds = array(json, where, key);
        if (bounds.size != 2) {
            throw new IllegalArgumentException(where + "." + key + " needs [from, to]");
        }
        return new Range(bounds.get(0).asDouble(), bounds.get(1).asDouble());
    }

    private static Jval.JsonArray array(Jval json, String where, String key) {
        Jval value = need(json, where, key);
        if (!value.isArray()) {
            throw new IllegalArgumentException(where + "." + key + " needs a list");
        }
        return value.asArray();
    }

    private static Jval need(Jval json, String where, String key) {
        if (!json.has(key)) {
            throw new IllegalArgumentException(where + " needs " + key);
        }
        return json.get(key);
    }

    /** A key nobody reads would otherwise be a check that silently never runs. */
    private static void known(Jval json, String where, String... keys) {
        if (!json.isObject()) {
            throw new IllegalArgumentException(where + " needs { }");
        }
        for (String key : json.asObject().keys()) {
            if (!List.of(keys).contains(key)) {
                throw new IllegalArgumentException(where + " has no " + key + ", only " + String.join(", ", keys));
            }
        }
    }

    /** Names of every unit and turret the plan mentions. */
    Set<String> participants() {
        Set<String> names = new LinkedHashSet<>(siege.units());
        siege.turrets().forEach(row -> names.add(row.block()));
        for (Pair pair : duels.pairs()) {
            names.add(pair.strong());
            names.add(pair.weak());
        }
        return names;
    }
}
