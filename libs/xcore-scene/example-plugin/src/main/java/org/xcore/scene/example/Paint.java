package org.xcore.scene.example;

import arc.graphics.Color;
import arc.graphics.Pixmap;
import arc.graphics.PixmapIO;
import arc.math.Mathf;
import arc.util.noise.Simplex;
import org.xcore.scene.Image;

import java.io.IOException;
import java.io.UncheckedIOException;

/** Draws pictures from formulas, so the plugin needs no art files. */
final class Paint {
    /** Sets the color at a point; {@code x} and {@code y} run from -1 to 1, {@code y} up. */
    interface Shader {
        void at(float x, float y, Color out);
    }

    private Paint() {}

    /** Every pixel is the mean of four points, which keeps edges smooth. */
    static Image image(String name, int width, int height, Shader shader) {
        Pixmap pixmap = new Pixmap(width, height);
        Color sample = new Color();
        for (int py = 0; py < height; py++) {
            for (int px = 0; px < width; px++) {
                float r = 0, g = 0, b = 0, a = 0;
                for (int i = 0; i < 4; i++) {
                    float x = (px + 0.25f + (i & 1) * 0.5f) / width * 2 - 1;
                    float y = 1 - (py + 0.25f + (i >> 1) * 0.5f) / height * 2;
                    sample.set(0, 0, 0, 0);
                    shader.at(x, y, sample);
                    sample.clamp();
                    r += sample.r * sample.a;
                    g += sample.g * sample.a;
                    b += sample.b * sample.a;
                    a += sample.a;
                }
                if (a > 0) pixmap.set(px, py, new Color(r / a, g / a, b / a, a / 4));
            }
        }
        return image(name, pixmap);
    }

    /** Takes the pixmap over: it is disposed. */
    static Image image(String name, Pixmap pixmap) {
        try {
            return Image.png(name, PixmapIO.writePngBytes(pixmap));
        } catch (IOException e) {
            throw new UncheckedIOException("Could not write " + name, e);
        } finally {
            pixmap.dispose();
        }
    }

    /** Fractal noise, 0..1, mostly around 0.5. */
    static float noise(int seed, double octaves, double falloff, double frequency, double x, double y, double z) {
        return Simplex.noise3d(seed, octaves, falloff, frequency, x, y, z);
    }

    static float len(float x, float y) {
        return Mathf.sqrt(x * x + y * y);
    }

    /** 0 below {@code from}, 1 above {@code to}, soft in between; also works downwards. */
    static float step(float from, float to, float value) {
        float t = Mathf.clamp((value - from) / (to - from));
        return t * t * (3 - 2 * t);
    }

    /** A color from evenly spaced stops. */
    static void ramp(Color out, float t, Color... stops) {
        float at = Mathf.clamp(t) * (stops.length - 1);
        int index = Math.min((int) at, stops.length - 2);
        out.set(stops[index]).lerp(stops[index + 1], at - index);
    }

    static Color[] colors(String... hex) {
        Color[] colors = new Color[hex.length];
        for (int i = 0; i < hex.length; i++) colors[i] = Color.valueOf(hex[i]);
        return colors;
    }
}
