package admintools.history;

public class HistoryEntry {
    public int x;
    public int y;
    public String name;
    public String uuid;
    public boolean valid;
    public long time;
    public long sequence;
    public boolean legacy;
    public int action_kind;
    public String action = "";
    public int block;
    public boolean destroy;
    public int rotation;
    public int config_type;
    public String config;
    /**
     * The author's player id, {@link HistoryRow#NO_PID} when the server does not know it. Null when the server sent no
     * such field: a TileLogger from before it, which ends the name with the id instead.
     */
    public Integer pid;
}
