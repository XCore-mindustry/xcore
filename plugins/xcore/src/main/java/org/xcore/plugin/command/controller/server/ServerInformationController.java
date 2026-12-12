package org.xcore.plugin.command.controller.server;

import arc.struct.ObjectSet;
import arc.struct.Seq;
import arc.util.Log;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import mindustry.gen.Groups;
import mindustry.gen.Player;
import mindustry.net.Administration.PlayerInfo;
import org.incendo.cloud.annotations.Argument;
import org.incendo.cloud.annotations.Command;
import org.incendo.cloud.annotations.CommandDescription;
import org.xcore.plugin.cloud.XCoreSender;
import org.xcore.plugin.command.controller.CloudServerController;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.service.FindService;
import org.xcore.plugin.session.SessionService;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static mindustry.Vars.netServer;

@Singleton
public class ServerInformationController implements CloudServerController {

    private final SessionService sessionService;
    private final FindService find;
    private final Async async;

    @Inject
    public ServerInformationController(SessionService sessionService,
                                       FindService find,
                                       Async async) {
        this.sessionService = sessionService;
        this.find = find;
        this.async = async;
    }

    @Command("players")
    @CommandDescription("Lists all online players with their internal IDs, Usernames, and IPs.")
    public void players(XCoreSender sender) {
        if (Groups.player.isEmpty()) {
            Log.info("No players online.");
            return;
        }
        Seq<Player> online = Groups.player.copy(new Seq<>());
        List<PlayerInfo> infos = new ArrayList<>();
        List<CompletableFuture<PlayerData>> lookups = new ArrayList<>();
        for (Player p : online) {
            infos.add(p.getInfo());
            lookups.add(sessionService.getOrLoadFromDbAsync(p.uuid()).toCompletableFuture());
        }
        afterAll(lookups, () -> {
            Log.info("Online players (@):", infos.size());
            for (int index = 0; index < infos.size(); index++) {
                PlayerInfo i = infos.get(index);
                PlayerData data = lookups.get(index).resultNow();
                Object pid = data != null ? data.pid : "?";
                String userTag = (data != null && data.username != null && !data.username.isBlank())
                        ? " [@" + data.username + "]"
                        : "";
                Log.info(" @&lm @ #@@ / IP: @", i.admin ? "&r[A]&c" : "&b[P]&c", i.plainLastName(), pid, userTag, i.lastIP);
            }
        });
    }

    @Command("info <query>")
    @CommandDescription("Finds detailed player info by Name, @Username, IP, UUID, or #ID.")
    public void info(XCoreSender sender, @Argument("query") String q) {
        async.onMain(find.resolvePlayerDataAsync(q), (data, error) -> {
            if (error != null) {
                Log.err("Player lookup of '" + q + "' failed", error);
                return;
            }
            PlayerInfo directInfo = (data != null && data.uuid != null) ? netServer.admins.getInfoOptional(data.uuid) : null;
            ObjectSet<PlayerInfo> set = (directInfo != null) ? ObjectSet.with(directInfo) : netServer.admins.findByName(q);

            if (set == null || set.isEmpty()) {
                Log.info("Nobody found.");
                return;
            }

            List<PlayerInfo> infos = new ArrayList<>();
            List<CompletableFuture<PlayerData>> lookups = new ArrayList<>();
            set.each(i -> {
                infos.add(i);
                lookups.add(sessionService.getOrLoadFromDbAsync(i.id).toCompletableFuture());
            });
            afterAll(lookups, () -> {
                for (int index = 0; index < infos.size(); index++) {
                    PlayerInfo i = infos.get(index);
                    PlayerData d = lookups.get(index).resultNow();
                    String userTag = (d != null && d.username != null && !d.username.isBlank()) ? " | Username: @" + d.username : "";
                    int pid = d != null ? d.pid : -1;

                    Log.info("[@] Trace for '@' (#@)@ / UUID: @", infos.size(), i.plainLastName(), pid, userTag, i.id);
                    Log.info("  Names: @ | IPs: @ | Joined: @", i.names, i.ips, i.timesJoined);
                }
            });
        });
    }

    /** Prints on the game thread once every lookup is back, so the lines stay together and in order. */
    private void afterAll(List<CompletableFuture<PlayerData>> lookups, Runnable print) {
        async.onMain(CompletableFuture.allOf(lookups.toArray(CompletableFuture[]::new)), (ignored, error) -> {
            if (error != null) {
                Log.err("Player lookup failed", error);
                return;
            }
            print.run();
        });
    }
}
