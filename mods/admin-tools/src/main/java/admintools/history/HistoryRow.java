package admintools.history;

import arc.Core;
import arc.util.Strings;
import mindustry.Vars;
import mindustry.gen.Iconc;

import java.util.Locale;
import java.util.regex.Pattern;

/** An immutable, display-ready record. Game content is resolved when the snapshot is taken. */
public record HistoryRow(long id, String player, int pid, String block, String symbol, long seconds, boolean valid,
                         String action, String config, String search) {
    /** Zero and negative PIDs belong to special players, so only this value means "unknown". */
    public static final int NO_PID = Integer.MIN_VALUE;
    private static final Pattern SUFFIX = Pattern.compile(" #(-?\\d{1,9})$");
    /** TileLogger's ActionKind ids 0-9, in order; 255 is a legacy snapshot. */
    private static final String[] ACTIONS = {"baseline", "build_started", "build_completed", "destroy_started",
            "destroy_completed", "rotate", "configure", "pickup", "drop", "admin_fill"};

    static HistoryRow fromGame(HistoryEntry entry) {
        var blocks = Vars.content.blocks();
        var block = entry.block >= 0 && entry.block < blocks.size ? blocks.get(entry.block) : null;
        String number = "#" + entry.block;
        String symbol = block != null && block.hasEmoji() ? block.emoji() : number;
        if (entry.block == 0) symbol = entry.destroy ? String.valueOf(Iconc.cancel) : String.valueOf(Iconc.ok);
        if (block != null && block.rotate) {
            symbol += switch (entry.rotation) {
                case 0 -> " " + Iconc.right;
                case 1 -> " " + Iconc.up;
                case 2 -> " " + Iconc.left;
                case 3 -> " " + Iconc.down;
                default -> "";
            };
        }
        // The server words the action in its own language; the client's bundle keeps the window in one language.
        String key = actionKey(entry);
        String action = key == null ? entry.action : Core.bundle.get(key, entry.action);
        return of(entry, block == null ? number : block.localizedName, symbol, action);
    }

    /** The bundle key for the entry's action, or null when only the server's text describes it. */
    static String actionKey(HistoryEntry entry) {
        // Old packets carry no action kind, so their default 0 does not mean a map baseline.
        if (entry.legacy) return null;
        if (entry.action_kind == 255) return "admintools.history.action.legacy";
        if (entry.action_kind < 0 || entry.action_kind >= ACTIONS.length) return null;
        return "admintools.history.action." + ACTIONS[entry.action_kind];
    }

    static HistoryRow of(HistoryEntry entry, String block, String symbol, String serverAction) {
        String name = plain(entry.name);
        // A number in the nickname is only part of the name: the id comes as a field of its own.
        int pid = entry.pid == null ? suffix(entry.name, name) : entry.pid;
        String player = entry.pid == null || pid == NO_PID ? name : name + " #" + pid;
        String config = entry.config == null ? "" : entry.config.replace("[[", "[");
        String action = plain(serverAction);
        String search = (player + "\n" + config).toLowerCase(Locale.ROOT);
        return new HistoryRow(entry.sequence, player, pid, block,
                (entry.destroy ? "[scarlet]" : "[white]") + symbol + "[]",
                entry.legacy ? entry.time & 0xffff : entry.time, entry.valid, action, config, search);
    }

    /**
     * The id at the end of a name from a TileLogger that sends no {@code pid} field. It always ends the name with
     * {@code #id}, or {@code #?} when the id is unknown, so a number inside the nickname cannot pose as one. It cuts
     * names at 128 characters, which could cut the id too. Never used when the field is there: newer servers send
     * the bare nickname.
     */
    private static int suffix(String name, String plain) {
        if (name == null || name.codePointCount(0, name.length()) >= 128) return NO_PID;
        var id = SUFFIX.matcher(plain);
        return id.find() ? Integer.parseInt(id.group(1)) : NO_PID;
    }

    private static String plain(String value) {
        return value == null ? "" : Strings.stripColors(value.replace("[[", "["));
    }

    String clock() {
        return digits(seconds / 3600) + ":" + digits(seconds / 60 % 60) + ":" + digits(seconds % 60);
    }

    private static String digits(long value) {
        return value < 10 ? "0" + value : "" + value;
    }

    String description() {
        if (config.isEmpty()) return action;
        return action.isEmpty() ? config : action + " · " + config;
    }
}
