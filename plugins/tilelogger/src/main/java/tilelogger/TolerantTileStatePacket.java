package tilelogger;

import org.xcore.plugin.model.PlayerPids;

/**
 * The history row for clients whose readers ignore unknown fields ({@code ModFeatures.TOLERANT_READERS}). Optional
 * fields go here, never into {@link TileStatePacket}: released strict clients reject a page with a field they do not
 * know.
 */
public class TolerantTileStatePacket extends TileStatePacket {
    /** The author's PID, or {@link PlayerPids#NONE}. The name no longer carries it. */
    public int pid = PlayerPids.NONE;

    public TolerantTileStatePacket() {}

    public TolerantTileStatePacket(TileState state, String name, int pid, String action) {
        super(state, name, action, false);
        this.pid = pid;
    }
}
