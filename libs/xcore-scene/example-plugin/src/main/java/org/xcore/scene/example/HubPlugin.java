package org.xcore.scene.example;

import arc.Core;
import arc.Events;
import arc.files.Fi;
import arc.struct.StringMap;
import arc.util.CommandHandler;
import arc.util.Log;
import arc.util.Strings;
import arc.util.Timer;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.game.EventType.PlayerLeave;
import mindustry.game.EventType.WorldLoadEvent;
import mindustry.game.Rules;
import mindustry.game.Team;
import mindustry.gen.Call;
import mindustry.gen.Groups;
import mindustry.gen.Iconc;
import mindustry.gen.Player;
import mindustry.io.JsonIO;
import mindustry.maps.Map;
import mindustry.mod.Plugin;
import mindustry.net.Host;
import org.xcore.scene.Stage;
import org.xcore.scene.example.HubScene.Port;

import java.util.HashMap;

/**
 * A prototype hub. {@code hub} in the server console opens it; {@code config/hub.json} lists the
 * servers and is written with XCore's own on the first run.
 */
public final class HubPlugin extends Plugin {
    private static final float STATUS_SECONDS = 5;

    private final java.util.Map<Player, Timer.Task> docking = new HashMap<>();
    private HubScene hub;
    private Stage stage;
    private boolean opening;

    @Override
    public void init() {
        Events.on(WorldLoadEvent.class, event -> {
            docking.values().forEach(Timer.Task::cancel);
            docking.clear();
            stage = opening ? Stage.install(hub.scene, HubScene.WIDTH / 2, HubScene.HEIGHT / 2) : null;
        });
        Events.on(PlayerLeave.class, event -> cancelDocking(event.player));
        Timer.schedule(this::refresh, 1, STATUS_SECONDS);
    }

    @Override
    public void registerServerCommands(CommandHandler handler) {
        handler.register("hub", "Close the current game and open the hub.", args -> open());
    }

    private void open() {
        if (hub == null) {
            hub = new HubScene(servers());
            for (Port port : hub.ports.values()) {
                port.arrived = this::startDocking;
                port.left = this::stopDocking;
                port.tapped = this::send;
            }
        }
        Vars.logic.reset();
        opening = true;
        try {
            Vars.world.loadGenerator(HubScene.WIDTH, HubScene.HEIGHT, tiles -> {
                tiles.fill();
                tiles.eachTile(tile -> tile.setFloor(Blocks.empty.asFloor()));
                tiles.get(HubScene.WIDTH / 2, HubScene.HEIGHT / 2).setBlock(Blocks.coreShard, Team.sharded);
            });
        } finally {
            opening = false;
        }
        Vars.state.map = new Map(StringMap.of("name", "XCore Hub"));
        Vars.state.rules = rules();
        Vars.logic.play();
        Vars.netServer.openServer();
        Log.info("The hub is open.");
    }

    private static Rules rules() {
        Rules rules = new Rules();
        rules.modeName = "Hub";
        rules.waves = false;
        rules.canGameOver = false;
        rules.borderDarkness = false;
        rules.staticFog = false;
        rules.possessionAllowed = false;
        rules.hideBannedBlocks = true;
        rules.bannedBlocks.addAll(Vars.content.blocks());
        rules.unitDamageMultiplier = 0;
        return rules;
    }

    private static HubServer[] servers() {
        Fi file = Vars.dataDirectory.child("hub.json");
        if (!file.exists()) {
            HubServer[] defaults = HubServer.defaults();
            file.writeString(JsonIO.json.prettyPrint(JsonIO.json.toJson(defaults, HubServer[].class, HubServer.class)));
            return defaults;
        }
        return JsonIO.json.fromJson(HubServer[].class, HubServer.class, file.readString());
    }

    private void refresh() {
        if (stage == null) return;
        for (Port port : hub.ports.values()) {
            Vars.net.pingHost(port.server.host, port.server.port,
                    host -> Core.app.post(() -> show(port, host)),
                    failure -> Core.app.post(() -> showDown(port)));
        }
    }

    private void show(Port port, Host host) {
        if (stage == null) return;
        stage.set(port.online, 1);
        stage.set(port.map, "[white]" + shorten(Strings.stripColors(host.mapname)));
        stage.set(port.stats, "[#98d982]" + Iconc.players + " " + host.players
                + (host.wave > 0 ? "   [accent]" + Iconc.waves + " " + host.wave : ""));
        port.players = host.players;
        countPlayers();
    }

    private void showDown(Port port) {
        if (stage == null) return;
        stage.set(port.online, 0);
        stage.set(port.map, "[gray]offline");
        stage.set(port.stats, "");
        port.players = 0;
        countPlayers();
    }

    private void countPlayers() {
        stage.set(hub.population, Groups.player.size() + hub.ports.values().stream().mapToInt(port -> port.players).sum());
    }

    private static String shorten(String text) {
        return text.length() <= 22 ? text : text.substring(0, 21) + "…";
    }

    private void startDocking(Port port, Player player) {
        if (stage.get(port.online) == 0) return;
        cancelDocking(player);
        stage.set(player, port.docking, 1);
        docking.put(player, Timer.schedule(() -> send(port, player), HubScene.DOCKING_SECONDS));
    }

    private void stopDocking(Port port, Player player) {
        cancelDocking(player);
        stage.set(player, port.docking, 0);
    }

    private void cancelDocking(Player player) {
        Timer.Task task = docking.remove(player);
        if (task != null) task.cancel();
    }

    private void send(Port port, Player player) {
        cancelDocking(player);
        if (stage.get(port.online) == 0) {
            player.sendMessage("[scarlet]" + port.server.name + " is offline.");
            return;
        }
        Call.connect(player.con, port.server.host, port.server.port);
    }
}
