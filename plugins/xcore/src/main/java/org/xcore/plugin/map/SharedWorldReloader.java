package org.xcore.plugin.map;

import arc.util.Log;
import arc.util.Strings;
import mindustry.game.Team;
import mindustry.gen.Groups;
import mindustry.gen.Player;
import mindustry.net.Packets.WorldStream;
import mindustry.net.WorldReloader;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static mindustry.Vars.net;
import static mindustry.Vars.netServer;
import static mindustry.Vars.state;

/**
 * A {@link WorldReloader} that packs the new world once instead of once per player, which on a full
 * server is most of the freeze at a map change. Use it exactly like the original; other plugins may too.
 *
 * <p>Every player gets the bytes Mindustry would write for them. Whenever that is not certain, the
 * players get their worlds from {@code NetServer.sendWorldAndAssets}, as before.
 *
 * <p>One difference: everybody's team is assigned before the first world is packed, not between two
 * sends. If a custom team assigner builds something, everyone finds it already in their world.
 */
public class SharedWorldReloader extends WorldReloader {
    private final List<Player> players = new ArrayList<>();
    private boolean began;

    @Override
    public void begin() {
        if (began) return;
        players.clear();
        if (net.server()) {
            for (Player player : Groups.player) {
                if (!player.isLocal()) players.add(player);
            }
        }
        super.begin();
        began = true;
    }

    @Override
    public void end() {
        List<Player> receivers = new ArrayList<>();
        for (Player player : players) {
            if (player.con == null) continue;
            boolean admin = player.admin;
            player.reset();
            player.admin = admin;
            if (state.rules.pvp) player.team(netServer.assignTeam(player, players));
            receivers.add(player);
        }

        if (state.data.hasExternalAssets()) {
            // The world follows later, when each client says it has the assets.
            receivers.forEach(netServer::sendWorldAndAssets);
        } else if (state.rules.fog) {
            // Under fog the world holds only the units a team can see.
            Map<Team, List<Player>> teams = new LinkedHashMap<>();
            for (Player player : receivers) teams.computeIfAbsent(player.team(), _ -> new ArrayList<>()).add(player);
            teams.values().forEach(SharedWorldReloader::sendWorld);
        } else {
            sendWorld(receivers);
        }
    }

    private static void sendWorld(List<Player> players) {
        Optional<SharedWorldStream> world = players.size() < 2 ? Optional.empty() : capture(players);
        for (Player player : players) {
            if (world.isEmpty()) {
                netServer.sendWorldAndAssets(player);
                continue;
            }
            var stream = world.get().forPlayer(player);
            player.con.sendStream(new WorldStream(), stream);
            Log.debug("Packed @ of world data to @ (@ / @)", Strings.formatByteCount(stream.size()),
                    player.name, player.con.address, player.uuid());
        }
    }

    private static Optional<SharedWorldStream> capture(List<Player> players) {
        try {
            var world = SharedWorldStream.capture(players.get(0), players.get(1));
            if (world.isEmpty()) Log.warn("The world is not the same for every player; packing it for each of them.");
            return world;
        } catch (RuntimeException e) {
            Log.err("Cannot share the world between players; packing it for each of them.", e);
            return Optional.empty();
        }
    }
}
