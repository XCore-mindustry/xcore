package org.xcore.plugin.command.controller.server;

import arc.util.Log;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.incendo.cloud.annotations.Argument;
import org.incendo.cloud.annotations.Command;
import org.incendo.cloud.annotations.CommandDescription;
import org.incendo.cloud.annotations.Default;
import org.xcore.plugin.cloud.XCoreSender;
import org.xcore.plugin.command.controller.CloudServerController;
import org.xcore.plugin.concurrent.StorageExecutor;
import org.xcore.plugin.gamemode.pvp.balance.MiniPvPCalibration;
import org.xcore.plugin.gamemode.pvp.rating.MiniPvPLadder;
import org.xcore.plugin.rating.match.MatchStore;

import static org.xcore.plugin.common.PLog.info;

/** Checks the Mini-PvP win chances against the match history before teams are balanced by them. */
@Singleton
@RequiredArgsConstructor
public class MiniPvPCalibrationController implements CloudServerController {
    private final MiniPvPLadder ladder;
    private final StorageExecutor storage;

    @Command("minipvp-calibration [matches]")
    @CommandDescription("Sets the Mini-PvP win chances against the latest rated matches. Read-only.")
    public void calibrate(XCoreSender sender,
                          @Argument(value = "matches", description = "How many recent matches to read, up to 5000")
                          @Default("1000") int matches) {
        if (matches < 1 || matches > MatchStore.MAX_RECENT) {
            Log.err("Read between 1 and @ matches.", MatchStore.MAX_RECENT);
            return;
        }
        storage.supply(() -> MiniPvPCalibration.of(ladder.ladder().recentMatches(matches)))
                .thenAccept(report -> report.lines().forEach(line -> info(line)))
                .exceptionally(error -> {
                    Log.err("MiniPvP calibration failed", error);
                    return null;
                });
    }
}
