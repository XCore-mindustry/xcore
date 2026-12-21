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
    /** The author's player id. Only servers that saw {@code tolerant-readers} send it; others leave it unknown. */
    public int pid = HistoryRow.NO_PID;
}
