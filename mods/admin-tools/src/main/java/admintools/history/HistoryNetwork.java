package admintools.history;

import arc.Core;
import arc.Events;
import arc.util.Time;
import mindustry.Vars;
import mindustry.game.EventType;
import mindustry.gen.Call;

public final class HistoryNetwork {
    private HistoryNetwork() {}

    public static HistoryTransport install() {
        var history = new HistoryTransport(Time::millis, Vars.net::client,
                text -> Call.serverPacketReliable("tilelogger_history_request", text), HistoryRow::fromGame);
        Vars.netClient.addPacketHandler("tilelogger_session", history::session);
        Vars.netClient.addPacketHandler("tilelogger_history_v2", history::page);
        Vars.netClient.addPacketHandler("tilelogger_history_tile", history::legacy);
        Vars.netClient.addPacketHandler("tilelogger_history_player", history::legacy);
        Events.run(EventType.Trigger.update, history::tick);
        Events.on(EventType.WorldLoadBeginEvent.class, event -> history.reset());
        Events.on(EventType.ResetEvent.class, event -> history.reset());
        Events.on(EventType.TapEvent.class, event -> {
            if (event.player != Vars.player || event.tile == null || Core.scene.hasMouse()) return;
            var tile = event.tile.build == null ? event.tile : event.tile.build.tile;
            history.tile(tile.x, tile.y);
        });
        return history;
    }
}
