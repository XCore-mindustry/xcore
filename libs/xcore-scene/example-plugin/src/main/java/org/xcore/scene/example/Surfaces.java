package org.xcore.scene.example;

import arc.graphics.Color;
import arc.math.Mathf;
import org.xcore.scene.example.Art.Surface;

import static org.xcore.scene.example.Paint.colors;
import static org.xcore.scene.example.Paint.len;
import static org.xcore.scene.example.Paint.noise;
import static org.xcore.scene.example.Paint.ramp;
import static org.xcore.scene.example.Paint.step;

/** A look for each server's planet. */
final class Surfaces {
    private Surfaces() {}

    /** Plain land in the given colors, low to high. */
    static Surface land(int seed, String... palette) {
        Color[] colors = colors(palette);
        return (x, y, z, out) -> ramp(out, relief(seed, x, y, z), colors);
    }

    /** Dark crust with glowing cracks. */
    static Surface lava(int seed, String... palette) {
        Color[] colors = colors(palette);
        Color hot = Color.valueOf("ffb03a"), white = Color.valueOf("fff0b0");
        return (x, y, z, out) -> {
            ramp(out, relief(seed, x, y, z), colors);
            float crack = Math.abs(noise(seed + 7, 4, 0.55, 1.7, x, y, z) - 0.5f);
            out.lerp(hot, step(0.045f, 0.012f, crack)).lerp(white, step(0.014f, 0, crack));
        };
    }

    /** Sea, shores and islands under thin clouds. */
    static Surface ocean(int seed) {
        Color[] sea = colors("0c2a63", "1c5fa8", "3fa4d8"), ground = colors("d9c787", "5f9e4c", "3c7340", "8c8574", "eef2f5");
        return (x, y, z, out) -> {
            float height = relief(seed, x, y, z);
            if (height < 0.52f) ramp(out, height / 0.52f, sea);
            else ramp(out, (height - 0.52f) / 0.42f, ground);
            float cloud = noise(seed + 11, 5, 0.6, 2.2, x * 1.4 + height * 0.5, y * 1.4, z);
            out.lerp(Color.white, step(0.58f, 0.78f, cloud) * 0.8f);
        };
    }

    /** Bands of gas wound into a spiral around the pole. */
    static Surface gas(int seed, String... palette) {
        Color[] colors = colors(palette);
        return (x, y, z, out) -> {
            float d = len(x, y), angle = Mathf.atan2(x, y);
            float wobble = noise(seed, 4, 0.55, 2.1, x, y, z) - 0.5f;
            float band = Mathf.sin(d * 11 - angle * 2 + wobble * 5.5f) * 0.5f + 0.5f;
            ramp(out, band * 0.8f + wobble * 0.5f + 0.1f, colors);
            out.lerp(Color.white, step(0.16f, 0.02f, d) * 0.7f);
        };
    }

    /** Land cut into hexagons with lit borders; every cell has its own shade. */
    static Surface hexes(int seed, String border, String... palette) {
        Color[] colors = colors(palette);
        Color line = Color.valueOf(border);
        return (x, y, z, out) -> {
            // Flattened out from the pole, so the cells crowd towards the edge as on a real ball.
            float d = len(x, y), bulge = d < 0.001f ? 1 : (float) Math.asin(Math.min(d, 1)) / d;
            float u = x * bulge * 3.4f, v = y * bulge * 3.4f;
            float q = u * 1.1547f, r = v - u * 0.57735f, s = -q - r;
            float rq = Math.round(q), rr = Math.round(r), rs = Math.round(s);
            float dq = Math.abs(rq - q), dr = Math.abs(rr - r), ds = Math.abs(rs - s);
            if (dq > dr && dq > ds) rq = -rr - rs;
            else if (dr > ds) rr = -rq - rs;
            float fq = q - rq, fr = r - rr, fs = -fq - fr;
            float edge = Math.max(Math.abs(fq - fr), Math.max(Math.abs(fr - fs), Math.abs(fs - fq)));
            float cell = Mathf.randomSeed((long) (rq * 31 + rr * 17 + seed), 0f, 1f);
            ramp(out, cell * 0.55f + relief(seed, x, y, z) * 0.5f, colors);
            out.lerp(line, step(0.8f, 0.96f, edge));
        };
    }

    /** Plates of metal divided by dark seams, some of them lit. */
    static Surface plates(int seed, String light, String... palette) {
        Color[] colors = colors(palette);
        Color lamp = Color.valueOf(light);
        return (x, y, z, out) -> {
            float d = len(x, y), bulge = d < 0.001f ? 1 : (float) Math.asin(Math.min(d, 1)) / d;
            float u = x * bulge * 3.2f + 20, v = y * bulge * 3.2f + 20;
            float half = Mathf.randomSeed((long) (Mathf.floor(u) * 53 + Mathf.floor(v) * 97 + seed), 0f, 1f) > 0.55f ? 2 : 1;
            float cu = (u * half) % 1, cv = (v * half) % 1;
            float seam = Math.max(Math.abs(cu - 0.5f), Math.abs(cv - 0.5f)) * 2;
            float plate = Mathf.randomSeed((long) (Mathf.floor(u * half) * 131 + Mathf.floor(v * half) * 311 + seed), 0f, 1f);
            ramp(out, plate * 0.7f + relief(seed, x, y, z) * 0.35f, colors);
            out.mul(1 - step(0.8f, 0.95f, seam) * 0.65f);
            out.a = 1;
            if (plate > 0.8f) out.lerp(lamp, step(0.5f, 0.2f, seam));
        };
    }

    /** Two halves at war along a ragged front. */
    static Surface front(int seed) {
        Color[] red = colors("3a0f16", "8c2230", "d8504e", "ff9a7a"), blue = colors("0f1a3f", "24439a", "4a86e0", "9ad0ff");
        Color fire = Color.valueOf("fff1c4");
        return (x, y, z, out) -> {
            float side = x + (noise(seed, 5, 0.6, 1.9, x, y, z) - 0.5f) * 0.8f;
            ramp(out, relief(seed + 3, x, y, z), side < 0 ? red : blue);
            out.lerp(fire, step(0.09f, 0, Math.abs(side)));
        };
    }

    /** Walls in circles around a citadel, with land between them. */
    static Surface fortress(int seed, String wall, String... palette) {
        Color[] colors = colors(palette);
        Color stone = Color.valueOf(wall);
        return (x, y, z, out) -> {
            ramp(out, relief(seed, x, y, z), colors);
            float d = len(x, y), angle = Mathf.atan2(x, y) * Mathf.radDeg + 360;
            for (int i = 0; i < 3; i++) {
                float radius = 0.2f + i * 0.24f;
                boolean gate = (angle + i * 45) % 90 < 26 / (i + 1f);
                if (!gate) out.lerp(stone, step(0.055f, 0.035f, Math.abs(d - radius)));
            }
            out.lerp(Color.white, step(0.09f, 0.05f, d));
        };
    }

    private static float relief(int seed, float x, float y, float z) {
        float bend = noise(seed + 90, 3, 0.5, 1.1, x, y, z) - 0.5f;
        return step(0.18f, 0.82f, noise(seed, 6, 0.58, 1.35, x + bend, y - bend, z + bend * 0.5f));
    }
}
