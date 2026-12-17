package org.xcore.plugin.event.handler;

import arc.util.Log;
import arc.util.Strings;
import com.ospx.flubundle.Bundle;
import com.ospx.flubundle.mindustry.Messenger;
import io.avaje.inject.PostConstruct;
import io.avaje.inject.PreDestroy;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import mindustry.game.EventType.GameOverEvent;
import mindustry.game.EventType.PlayEvent;
import mindustry.game.EventType.PlayerLeave;
import mindustry.game.Rules;
import mindustry.game.Team;
import mindustry.gen.Groups;
import mindustry.io.JsonIO;
import mindustry.net.Packets;
import org.xcore.protocol.generated.messages.server.ServerMessages.ServerActionV1;
import org.xcore.plugin.common.PluginState;
import org.xcore.plugin.concurrent.ScheduledTasks;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.model.enums.FinishReason;
import org.xcore.plugin.service.GameDataService;
import org.xcore.plugin.service.MapStatsService;
import org.xcore.plugin.service.MatchStartService;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.startup.ShutdownOrder;

import java.util.concurrent.atomic.AtomicInteger;

import static com.ospx.flubundle.Bundle.args;
import static mindustry.Vars.*;

@Singleton
public class GameLifecycleHandler {

    private final MatchStartService matchStarts;
    private final NetworkService network;
    private final TomlXcoreConfig config;
    private final Bundle bundle;
    private final PluginState pluginState;
    private final GameDataService gameDataService;
    private final MapStatsService mapStatsService;
    private final ScheduledTasks tasks = new ScheduledTasks(GameLifecycleHandler.class);
    // Nobody to warn on an empty server, and a longer countdown would let a joining player in only to drop them.
    private static final int EMPTY_COUNTDOWN = 1;
    private boolean restarting;

    @Inject
    public GameLifecycleHandler(MatchStartService matchStarts,
                                NetworkService network,
                                TomlXcoreConfig config,
                                Bundle bundle,
                                PluginState pluginState,
                                GameDataService gameDataService,
                                MapStatsService mapStatsService) {
        this.matchStarts = matchStarts;
        this.network = network;
        this.config = config;
        this.bundle = bundle;
        this.pluginState = pluginState;
        this.gameDataService = gameDataService;
        this.mapStatsService = mapStatsService;
    }

    public void onPlayEvent(PlayEvent event) {
        // Opt-in: with statistics off, HexedCore still relies on there being no lifecycle game.
        if (config.statistics.enabled && gameDataService.getCurrent() == null && state.map != null
                && state.map.file != null && !"external".equals(config.statistics.historyOwner)) {
            // modeName classifies the game; the map record is keyed by the canonical mode, as everywhere else.
            matchStarts.start(state.map, state.rules.modeName, state.rules.mode().name());
        }
        String mapName = state.map == null ? "<null>" : state.map.plainName();
        String mapFile = state.map == null || state.map.file == null ? "<null>" : state.map.file.name();
        String rawRules = state.map == null ? null : state.map.tags.get("rules");

        if (rawRules == null || rawRules.isBlank()) {
            Log.err("Loaded map '@' (file='@') without rules tag; skipping JsonIO rules merge",
                    mapName, mapFile);
            return;
        }

        var mapRules = JsonIO.read(Rules.class, rawRules);
        if (mapRules != null) {
            state.rules.bannedBlocks.addAll(mapRules.bannedBlocks);
            state.rules.bannedUnits.addAll(mapRules.bannedUnits);
            state.rules.revealedBlocks.addAll(mapRules.revealedBlocks);
            Log.info("@ banned blocks, @ banned units, @ revealed blocks",
                    mapRules.bannedBlocks.size, mapRules.bannedUnits.size, mapRules.revealedBlocks.size);
        }
    }

    public void onGameOver(GameOverEvent event) {
        String message = "Game over!";
        // Null-safe like the statistics below: a game over is not guaranteed a loaded map or a winner.
        String mapName = state.map == null ? "<unknown>" : Strings.capitalize(Strings.stripColors(state.map.name()));

        if (state.rules.waves) {
            message = Strings.format(
                    "Game over! Reached wave @ with @ players online on map @.",
                    state.wave, Groups.player.size(), mapName);
        } else if (state.rules.pvp && event.winner != null) {
            message = Strings.format(
                    "Game over! Team @ is victorious with @ players online on map @.",
                    event.winner.name, Groups.player.size(), mapName);
        }

        network.post(new ServerActionV1(message, config.server.name));

        if (state.map != null && !state.isMenu()) {
            String fileName = state.map.file == null ? null : state.map.file.name();
            boolean isWin = event.winner != null && event.winner != state.rules.waveTeam;

            mapStatsService.registerCompletedGame(
                    state.map.plainName(),
                    fileName,
                    state.map.author(),
                    state.rules.mode().name(),
                    (long) ((state.tick / 60f) * 1000f),
                    isWin
            );
        }

        if (pluginState.restartOnGameOver) restart(10);
    }

    public void onWorldReload(String event) {
        if (event == null || event.isBlank()) {
            return;
        }

        if (event.startsWith("rvsb_game_over:")) {
            handleRvsbGameOver(event.substring("rvsb_game_over:".length()));
            return;
        }

        if ((event.equals("rvsb_world-reload") || event.equals("rvsb-world-reload")) && pluginState.restartOnGameOver) {
            restart(10);
        }
    }

    private void handleRvsbGameOver(String winnerName) {
        if (winnerName == null || winnerName.isBlank()) {
            gameDataService.finishGame(null, FinishReason.NATURAL);
            return;
        }

        Team winner = null;
        for (var team : Team.all) {
            if (team != null && winnerName.equalsIgnoreCase(team.name)) {
                winner = team;
                break;
            }
        }
        gameDataService.finishGame(winner, FinishReason.NATURAL);
    }

    @PostConstruct
    public void start() {
        if (config.statistics.enabled) tasks.every(5, 5, gameDataService::syncTeams);
    }

    @PreDestroy(priority = ShutdownOrder.STOP_PRODUCERS)
    public void stop() {
        tasks.close();
    }

    /**
     * gg-restart. An empty server restarts now: a paused empty game never reaches game over.
     * A busy one restarts after its round, or as soon as its last player leaves.
     */
    public void armRestart(boolean on) {
        pluginState.restartOnGameOver = on;
        if (on && Groups.player.isEmpty()) restart(EMPTY_COUNTDOWN);
    }

    public void onPlayerLeave(PlayerLeave event) {
        // The leaving player is still in Groups.player while PlayerLeave fires.
        if (pluginState.restartOnGameOver && Groups.player.count(p -> p != event.player) == 0) restart(EMPTY_COUNTDOWN);
    }

    private void restart(int seconds) {
        if (restarting) return;
        restarting = true;
        AtomicInteger secondsLeft = new AtomicInteger(seconds);
        Messenger messenger = Messenger.of(bundle);
        tasks.every(0, 1, () -> {
            // Each player in their selected language, also those whose session is not loaded yet.
            messenger.all().announce("server-restart-countdown", args("seconds", secondsLeft.get()));
            if (secondsLeft.decrementAndGet() == 0) {
                netServer.kickAll(Packets.KickReason.serverRestarting);
                System.exit(0);
            }
        });
    }
}
