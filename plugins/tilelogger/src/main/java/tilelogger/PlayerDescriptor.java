package tilelogger;

import org.xcore.plugin.model.PlayerPids;

public class PlayerDescriptor {
    public String name;
    public String uuid;
    public int id;

    public PlayerDescriptor(String name, String uuid, int id) {
        this.name = name;
        this.uuid = uuid;
        this.id = id;
    }

    /** AdminTools reads the PID from this suffix. Unknown ids keep one too, so a nickname ending in #5 is not a PID. */
    public String toString() {
        return name + " [gray]#[white]" + (PlayerPids.isAssigned(id) ? id : "?");
    }
}
