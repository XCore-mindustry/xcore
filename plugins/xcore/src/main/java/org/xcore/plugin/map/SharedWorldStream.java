package org.xcore.plugin.map;

import arc.util.io.Writes;
import mindustry.gen.Player;
import mindustry.net.NetworkIO;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.Optional;
import java.util.zip.Adler32;
import java.util.zip.Deflater;

/**
 * One world for many players. {@link NetworkIO#writeWorld} writes the same bytes for everyone
 * except the player's own section, so the parts around that section are deflated once and each
 * player's section is put between them.
 *
 * <p>The format is never copied here: Mindustry writes the world, and {@link #capture} finds the
 * section in what it wrote and proves the result against what it writes for a second player.
 */
final class SharedWorldStream {
    /** Longest run of bytes one stored deflate block holds. */
    private static final int MAX_STORED = 0xFFFF;

    private final byte[] head;
    private final byte[] tail;
    private final byte[] packedHead;
    private final byte[] packedTail;

    private SharedWorldStream(byte[] head, byte[] tail) {
        this.head = head;
        this.tail = tail;
        this.packedHead = deflate(head, false);
        this.packedTail = deflate(tail, true);
    }

    /**
     * Takes the world as it is now.
     *
     * @return empty when the two players' worlds differ in more than their own sections, or when the
     * section cannot be told apart; the caller then sends each player a world of their own
     */
    static Optional<SharedWorldStream> capture(Player first, Player second) {
        byte[] world = world(first);
        byte[] own = section(first);
        int start = indexOf(world, own, 0);
        if (start < 0 || indexOf(world, own, start + 1) >= 0) return Optional.empty();

        byte[] head = Arrays.copyOf(world, start);
        byte[] tail = Arrays.copyOfRange(world, start + own.length, world.length);
        if (!isJoined(world(second), head, section(second), tail)) return Optional.empty();
        return Optional.of(new SharedWorldStream(head, tail));
    }

    /** The zlib stream of this player's world. It inflates to what {@link NetworkIO#writeWorld} writes for them. */
    ByteArrayOutputStream forPlayer(Player player) {
        byte[] own = section(player);
        var checksum = new Adler32();
        checksum.update(head);
        checksum.update(own);
        checksum.update(tail);

        var out = new ByteArrayOutputStream(packedHead.length + own.length + packedTail.length + 16);
        out.write(0x78); // zlib header: deflate, 32K window, default level
        out.write(0x9C);
        out.writeBytes(packedHead);
        writeStored(out, own);
        out.writeBytes(packedTail);
        int value = (int) checksum.getValue();
        for (int shift = 24; shift >= 0; shift -= 8) out.write(value >>> shift);
        return out;
    }

    private static byte[] world(Player player) {
        var out = new ByteArrayOutputStream(1 << 16);
        NetworkIO.writeWorld(player, out);
        return out.toByteArray();
    }

    private static byte[] section(Player player) {
        var out = new ByteArrayOutputStream(128);
        try (var stream = new DataOutputStream(out)) {
            stream.writeInt(player.id);
            player.write(new Writes(stream));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    /** Raw deflate blocks that end on a byte boundary and refer to nothing before them, so they can be joined. */
    private static byte[] deflate(byte[] data, boolean last) {
        var deflater = new Deflater(Deflater.DEFAULT_COMPRESSION, true);
        try {
            var out = new ByteArrayOutputStream(data.length / 4 + 64);
            var buffer = new byte[1 << 14];
            deflater.setInput(data);
            if (last) deflater.finish();
            int written;
            do {
                written = deflater.deflate(buffer, 0, buffer.length, last ? Deflater.NO_FLUSH : Deflater.SYNC_FLUSH);
                out.write(buffer, 0, written);
            } while (last ? !deflater.finished() : written == buffer.length);
            return out.toByteArray();
        } finally {
            deflater.end();
        }
    }

    /** Uncompressed deflate blocks. The section is about a hundred bytes: not worth a {@link Deflater} per player. */
    private static void writeStored(ByteArrayOutputStream out, byte[] data) {
        for (int from = 0; from < data.length; from += MAX_STORED) {
            int length = Math.min(MAX_STORED, data.length - from);
            out.write(0); // a stored block that is not the last one
            out.write(length);
            out.write(length >>> 8);
            out.write(~length);
            out.write(~length >>> 8);
            out.write(data, from, length);
        }
    }

    private static int indexOf(byte[] data, byte[] part, int from) {
        for (int at = from; at <= data.length - part.length; at++) {
            if (matches(data, at, part)) return at;
        }
        return -1;
    }

    private static boolean isJoined(byte[] data, byte[] head, byte[] own, byte[] tail) {
        return data.length == head.length + own.length + tail.length
                && matches(data, 0, head)
                && matches(data, head.length, own)
                && matches(data, head.length + own.length, tail);
    }

    private static boolean matches(byte[] data, int at, byte[] part) {
        return Arrays.equals(data, at, at + part.length, part, 0, part.length);
    }
}
