package admintools.history;

import admintools.client.ClientSession;
import arc.Core;
import arc.Events;
import mindustry.Vars;
import mindustry.game.EventType;

public final class HistoryNetwork {
    private HistoryNetwork() {}

    /** The caller registers the result with the session, which resets it with every world. */
    public static HistoryTransport install(ClientSession connection) {
        var history = new HistoryTransport(connection, HistoryRow::fromGame);
        Vars.netClient.addPacketHandler("tilelogger_session", history::session);
        Vars.netClient.addPacketHandler("tilelogger_history_v2", history::page);
        Vars.netClient.addPacketHandler("tilelogger_history_tile", history::legacy);
        Vars.netClient.addPacketHandler("tilelogger_history_player", history::legacy);
        Events.on(EventType.TapEvent.class, event -> {
            if (event.player != Vars.player || event.tile == null || Core.scene.hasMouse()) return;
            var tile = event.tile.build == null ? event.tile : event.tile.build.tile;
            history.tile(tile.x, tile.y);
        });
        return history;
    }
}
