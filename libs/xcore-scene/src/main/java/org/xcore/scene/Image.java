package org.xcore.scene;

import java.nio.ByteBuffer;

/**
 * A picture for a {@link Sprite}: either a PNG of the scene's own or a sprite the game already has.
 *
 * <p>A PNG becomes an asset of the world. The client downloads it before the world opens and keeps
 * it in its cache by content, so a player pays for it once, not on every join.
 */
public sealed interface Image {
    /** The largest side the client accepts ({@code DataPatcher.maxImageSize}). */
    int MAX_SIDE = 2000;

    /** The name of the region in the client's atlas. */
    String region();

    /** A sprite of the game itself, such as {@code "flare"} or {@code "core-shard"}. Costs nothing. */
    record Game(String region) implements Image {}

    /** A PNG of the scene's own. */
    record Png(String name, byte[] bytes, int width, int height) implements Image {
        @Override
        public String region() {
            return "dp-" + name; // DataImagePacker.regionPrefix
        }

        @Override
        public String toString() {
            return "Png(" + name + ", " + width + "x" + height + ")";
        }
    }

    static Image game(String region) {
        return new Game(region);
    }

    /** @param name letters, digits, {@code -} and {@code _}; unique among the world's images */
    static Image png(String name, byte[] bytes) {
        if (!name.matches("[A-Za-z0-9_-]+")) throw new IllegalArgumentException("Bad image name: " + name);
        if (bytes.length < 24 || ByteBuffer.wrap(bytes).getLong() != 0x89504e470d0a1a0aL) {
            throw new IllegalArgumentException("Not a PNG: " + name);
        }
        int width = ByteBuffer.wrap(bytes).getInt(16), height = ByteBuffer.wrap(bytes).getInt(20);
        if (width > MAX_SIDE || height > MAX_SIDE) {
            throw new IllegalArgumentException(name + " is " + width + "x" + height + "; the client takes " + MAX_SIDE + " at most");
        }
        return new Png(name, bytes, width, height);
    }
}
