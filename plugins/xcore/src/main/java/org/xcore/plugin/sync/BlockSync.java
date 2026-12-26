package org.xcore.plugin.sync;

import arc.Core;
import arc.util.io.ReusableByteOutStream;
import arc.util.io.Writes;
import mindustry.Vars;
import mindustry.gen.Building;
import mindustry.gen.Call;
import mindustry.gen.Groups;
import mindustry.world.meta.BlockFlag;

import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Sends the state of synced blocks (turrets, factories, generators, storage) evenly over
 * {@link #INTERVAL}. {@code NetServer.writeBlockSnapshots} sends all of them to everyone in one tick.
 *
 * <p>The place of a block in the cycle follows from its position alone. So every block goes out once
 * per cycle, one built in the middle of a cycle waits no longer than with Mindustry, and nothing is
 * remembered about blocks that are gone or about the last map.
 */
final class BlockSync {
    /** The period of {@code NetServer.blockSyncTime}. */
    static final long INTERVAL = 6000;
    /** Below this many blocks per send the packets would be nearly empty. */
    static final int BLOCKS_PER_SEND = 128;
    /** The most sends per cycle, a power of two. */
    private static final int SLOTS = 256;
    /** As {@code NetServer.maxSnapshotSize}. */
    private static final int MAX_BYTES = 800;
    /** Mindustry's switch for its own sending. The server has no value of its own unless an admin sets one. */
    private static final String SETTING = "blocksync";

    private final ReusableByteOutStream bytes = new ReusableByteOutStream();
    private final DataOutputStream data = new DataOutputStream(bytes);
    private final Writes writes = new Writes(data);
    private boolean active;
    private long cycleStart;
    /** Slots already sent in this cycle. */
    private int sent;
    /** Into how many sends the cycle is divided now, a power of two. */
    private int sends = 1;

    void update(long now) throws IOException {
        if (!holdMindustry(now)) return;

        long elapsed = now - cycleStart;
        int blocks = count();
        while (sends < SLOTS && blocks > sends * BLOCKS_PER_SEND) sends *= 2;
        int due = SLOTS;
        if (elapsed < INTERVAL) {
            due = (int) (elapsed * sends / INTERVAL) * (SLOTS / sends);
        } else if (shrink(blocks)) {
            // Fewer sends come later in the cycle, so a block already sent in this one would wait
            // up to twice the interval for the next: it goes out again now.
            sent = 0;
        }
        if (due > sent) {
            if (!Groups.player.isEmpty()) send(sent, due);
            sent = due;
        }
        if (elapsed >= INTERVAL) {
            cycleStart = now;
            sent = 0;
        }
    }

    /** Lets Mindustry send all blocks in the next tick and every {@link #INTERVAL} after that. */
    void release() {
        if (active) Core.settings.defaults(SETTING, true);
        active = false;
    }

    /**
     * Changes only the default of Mindustry's setting: defaults are never saved, and a value that an
     * admin has set wins. With such a value, on or off, blocks are Mindustry's business.
     */
    private boolean holdMindustry(long now) {
        if (Core.settings.has(SETTING)) {
            release();
            return false;
        }
        boolean mindustrySends = Core.settings.getBool(SETTING);
        if (!active) {
            if (!mindustrySends) return false;
            active = true;
            cycleStart = now;
            sent = 0;
        }
        if (mindustrySends) Core.settings.defaults(SETTING, false);
        return true;
    }

    /** Shrinks late, so that a count around a limit does not move the blocks to and fro. */
    private boolean shrink(int blocks) {
        int before = sends;
        while (sends > 1 && blocks < sends * BLOCKS_PER_SEND / 16) sends /= 2;
        return sends < before;
    }

    private static int count() {
        int count = 0;
        for (var team : Vars.state.teams.present) {
            count += Vars.indexer.getFlagged(team.team, BlockFlag.synced).size;
        }
        return count;
    }

    /** What {@code NetServer.writeBlockSnapshots} does, for the blocks in slots {@code from} to {@code to}. */
    private void send(int from, int to) throws IOException {
        short amount = 0;
        for (var team : Vars.state.teams.present) {
            for (Building build : Vars.indexer.getFlagged(team.team, BlockFlag.synced)) {
                int slot = slot(build.pos());
                if (slot < from || slot >= to) continue;

                data.writeInt(build.pos());
                data.writeShort(build.block.id);
                build.writeSync(writes);
                amount++;
                if (bytes.size() > MAX_BYTES) {
                    flush(amount);
                    amount = 0;
                }
            }
        }
        if (amount > 0) flush(amount);
    }

    private void flush(short amount) {
        Call.blockSnapshot(amount, bytes.toByteArray());
        bytes.reset();
    }

    /** Neighbouring positions land far apart, and all slots get about the same number of blocks. */
    static int slot(int pos) {
        return pos * 0x9E3779B9 >>> 24;
    }
}
