package admintools.history;

import arc.util.Strings;
import mindustry.Vars;
import mindustry.gen.Iconc;

import java.util.Locale;

/** An immutable, display-ready record. Game content is resolved when the snapshot is taken. */
public record HistoryRow(long id, String player, String block, String symbol, long seconds, boolean valid,
                         String action, String config, String search) {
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
        return of(entry, block == null ? number : block.localizedName, symbol);
    }

    static HistoryRow of(HistoryEntry entry, String block, String symbol) {
        String player = plain(entry.name);
        String config = entry.config == null ? "" : entry.config.replace("[[", "[");
        String action = plain(entry.action);
        String search = (player + "\n" + config).toLowerCase(Locale.ROOT);
        return new HistoryRow(entry.sequence, player, block,
                (entry.destroy ? "[scarlet]" : "[white]") + symbol + "[]",
                entry.legacy ? entry.time & 0xffff : entry.time, entry.valid, action, config, search);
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
