package org.xcore.scene.example;

import arc.graphics.Color;
import arc.graphics.Pixmap;
import arc.math.Mathf;
import org.xcore.scene.Image;

import java.io.IOException;
import java.io.InputStream;

import static org.xcore.scene.example.Paint.colors;
import static org.xcore.scene.example.Paint.image;
import static org.xcore.scene.example.Paint.len;
import static org.xcore.scene.example.Paint.noise;
import static org.xcore.scene.example.Paint.ramp;
import static org.xcore.scene.example.Paint.step;

/** The pictures of the hub. Together about 1.6 million pixels: one 2048x2048 page in the client's atlas. */
final class Art {
    /** A planet's surface as seen from above its pole. */
    interface Surface {
        /** {@code x, y, z} is a point on the unit sphere, {@code z} towards the viewer. */
        void at(float x, float y, float z, Color out);
    }

    final Image space = image("hub-space", 1024, 588, Art::space);
    final Image glow = image("hub-glow", 128, 128, (x, y, out) -> {
        float d = Mathf.clamp(1 - len(x, y));
        out.set(1, 1, 1, d * d * d);
    });
    final Image rays = image("hub-rays", 256, 256, Art::rays);
    final Image star = image("hub-star", 64, 64, (x, y, out) -> {
        float d = len(x, y), cross = Math.max(spike(x, y), spike(y, x));
        out.set(1, 1, 1, Math.max(cross, step(0.3f, 0, d)));
    });
    /** Night on the far side and a faint shine on the near one; light comes from the right. */
    final Image shade = image("hub-shade", 256, 256, Art::shade);
    /** Air glowing around a planet, more on the lit side. */
    final Image air = image("hub-air", 256, 256, Art::air);
    final Image[] rocks = {rock(1), rock(2), rock(3)};
    /** The two halves of a planet's rings: one goes behind the planet, the other in front of it. */
    final Image beltBack = belt("hub-belt-back", 1), beltFront = belt("hub-belt-front", -1);
    final Image comet = image("hub-comet", 256, 32, (x, y, out) -> {
        float along = (x + 1) / 2, wide = Math.abs(y) / (0.12f + 0.75f * along);
        float head = step(0.16f, 0, len((x - 0.92f) * 8, y) * 0.16f);
        out.set(0.75f + along * 0.25f, 0.9f, 1, Math.max(along * along * step(1, 0, wide) * step(1, 0.92f, along), head));
    });
    final Image title = title();
    final Image emblem = emblem();

    private static Image belt(String name, int half) {
        return image(name, 320, 48, (x, y, out) -> {
            // The picture is one half of an ellipse, so its height is the ellipse's half height.
            float d = len(x, half > 0 ? (y + 1) / 2 : (1 - y) / 2);
            float grain = noise(77, 4, 0.6, 9, d, 0, 0);
            float gap = 1 - step(0.03f, 0.012f, Math.abs(d - 0.83f)) * 0.85f;
            out.set(1, 1, 1, step(0.66f, 0.7f, d) * step(1, 0.96f, d) * gap * (0.35f + grain * 0.75f));
        });
    }

    private static float spike(float along, float across) {
        return Mathf.pow(Mathf.clamp(1 - Math.abs(along)), 3) * step(0.09f, 0, Math.abs(across));
    }

    private static final Color[] NEBULA = colors("05060a", "0b0f1c", "18203a", "33284f", "5a3a4e");

    private static void space(float x, float y, Color out) {
        double u = x * 1.74, v = y;
        float bend = noise(3, 3, 0.5, 1.2, u, v, 0);
        float cloud = noise(5, 6, 0.55, 1.1, u + bend * 0.9, v - bend * 0.7, 2);
        float dust = noise(9, 5, 0.6, 2.4, u - bend, v + bend, 7);
        float band = step(0.95f, 0.05f, Math.abs(y - x * 0.35f + (bend - 0.5f) * 0.8f));
        ramp(out, step(0.35f, 0.95f, cloud) * (0.35f + band * 0.85f), NEBULA);
        out.mul(0.55f + dust * 0.75f);
        float warm = Mathf.clamp(1 - len(x * 1.2f, y * 1.1f));
        out.add(0.16f * warm * warm, 0.10f * warm * warm, 0.03f * warm * warm);
        stars(x, y, 90, 0.80f, 0.5f, out);
        stars(x, y, 34, 0.86f, 1, out);
        out.a = step(1, 0.8f, Math.abs(x)) * step(1, 0.75f, Math.abs(y));
    }

    /** At most one star to a cell, somewhere in it, each with its own size, brightness and warmth. */
    private static void stars(float x, float y, float cells, float rarity, float brightness, Color out) {
        float u = (x + 1) * cells * 1.74f, v = (y + 1) * cells;
        int cx = Mathf.floor(u), cy = Mathf.floor(v);
        long cell = cx * 7919L + cy * 104729L + (long) cells;
        if (Mathf.randomSeed(cell, 0f, 1f) < rarity) return;
        float size = Mathf.randomSeed(cell + 1, 0.1f, 0.26f);
        float dx = u - cx - Mathf.randomSeed(cell + 2, 0.3f, 0.7f), dy = v - cy - Mathf.randomSeed(cell + 3, 0.3f, 0.7f);
        float shine = step(size, 0, len(dx, dy)) * Mathf.randomSeed(cell + 4, 0.25f, 1f) * brightness;
        float warmth = Mathf.randomSeed(cell + 5, 0f, 1f);
        out.add(shine * (0.7f + warmth * 0.3f), shine * 0.85f, shine * (1 - warmth * 0.35f));
    }

    private static void rays(float x, float y, Color out) {
        float d = len(x, y), angle = Mathf.atan2(x, y);
        double ax = Math.cos(angle), ay = Math.sin(angle);
        float ray = step(0.45f, 0.85f, noise(21, 4, 0.6, 3.2, ax, ay, 0));
        out.set(1, 1, 1, ray * Mathf.pow(Mathf.clamp(1 - d), 1.6f) * step(0.1f, 0.3f, d));
    }

    private static void shade(float x, float y, Color out) {
        float d = len(x, y);
        if (d > 1) return;
        float z = Mathf.sqrt(1 - d * d);
        float light = x * 0.82f + z * 0.57f;
        float night = step(0.75f, -0.25f, light);
        float shine = Mathf.pow(Mathf.clamp(x * 0.5f + z * 0.866f), 14) * 0.35f;
        float rim = Mathf.pow(1 - z, 3) * Mathf.clamp(light + 0.3f) * 0.5f;
        float bright = shine + rim;
        if (bright > night) out.set(1, 1, 1, bright - night);
        else out.set(0.01f, 0.012f, 0.04f, (night - bright) * 0.93f);
        out.a = Math.max(out.a, step(0.96f, 1, d) * 0.25f);
    }

    private static void air(float x, float y, Color out) {
        float d = len(x, y), edge = 0.74f;
        float side = 0.45f + 0.55f * Mathf.clamp((x / Math.max(d, 0.01f) + 1) / 2);
        float outside = d < edge ? step(edge - 0.12f, edge, d) : Mathf.pow(Mathf.clamp(1 - (d - edge) / (1 - edge)), 2.4f);
        out.set(1, 1, 1, outside * side);
    }

    private static Image rock(int seed) {
        Color[] grey = colors("2b2a33", "5d5a66", "8f8a8c", "b9b1a6");
        return image("hub-rock" + seed, 48, 48, (x, y, out) -> {
            float angle = Mathf.atan2(x, y);
            float edge = 0.55f + 0.4f * noise(seed, 3, 0.5, 1.3, Math.cos(angle), Math.sin(angle), seed);
            float d = len(x, y) / edge;
            if (d > 1) return;
            float bumps = noise(seed + 40, 4, 0.6, 2.5, x, y, 0);
            ramp(out, bumps * 0.8f + (x + y) * 0.28f, grey);
            out.a = 1;
        });
    }

    /** {@code (x, y)} is where the point is on the disc; the sphere's height there is worked out. */
    static Image planet(String id, Surface surface) {
        return image("hub-planet-" + id, 208, 208, (x, y, out) -> {
            float d = len(x, y);
            if (d > 1) return;
            surface.at(x, y, Mathf.sqrt(1 - d * d), out);
            out.a = 1;
        });
    }

    private static final String[] LETTERS = {
            "#...#..#####..#####..#####..#####",
            "##.##..##.....##.##..##.##..##...",
            ".###...##.....##.##..##.##..##...",
            "..#....##.....##.##..####...####.",
            ".###...##.....##.##..##.##..##...",
            "##.##..##.....##.##..##.##..##...",
            "#...#..#####..#####..##.##..#####",
    };

    /** The name in square letters with a light edge on top, like the game's own blocks. */
    private static Image title() {
        int columns = LETTERS[0].length(), rows = LETTERS.length;
        Color[] gold = colors("fff2cf", "ffd37f", "e8a04e", "c9713f");
        return image("hub-title", (columns + 2) * 12, (rows + 2) * 12, (x, y, out) -> {
            float column = (x + 1) / 2 * (columns + 2) - 1, row = (1 - y) / 2 * (rows + 2) - 1;
            boolean ink = ink(column, row);
            if (ink) {
                ramp(out, row / rows, gold);
                if (!ink(column, row - 0.22f)) out.lerp(Color.white, 0.6f);
                if (!ink(column, row + 0.22f)) out.mul(0.62f);
                out.a = 1;
            } else {
                boolean near = false;
                for (int i = 0; i < 12 && !near; i++) {
                    near = ink(column + Mathf.cosDeg(i * 30) * 0.34f, row + Mathf.sinDeg(i * 30) * 0.34f);
                }
                if (near) out.set(0.1f, 0.08f, 0.12f, 0.95f);
            }
        });
    }

    private static boolean ink(float column, float row) {
        int c = Mathf.floor(column), r = Mathf.floor(row);
        return r >= 0 && r < LETTERS.length && c >= 0 && c < LETTERS[0].length() && LETTERS[r].charAt(c) == '#';
    }

    /** The network's icon, twice as large with hard pixels, so the client's smoothing does not blur it. */
    private static Image emblem() {
        try (InputStream in = Art.class.getResourceAsStream("/emblem.png")) {
            Pixmap small = new Pixmap(in.readAllBytes());
            Pixmap large = new Pixmap(small.width * 2, small.height * 2);
            large.each((x, y) -> large.setRaw(x, y, small.getRaw(x / 2, y / 2)));
            small.dispose();
            return image("hub-emblem", large);
        } catch (IOException e) {
            throw new IllegalStateException("The plugin's emblem.png cannot be read", e);
        }
    }
}
