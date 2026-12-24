package org.xcore.plugin.command.controller.server;

import arc.util.Log;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.incendo.cloud.annotation.specifier.Greedy;
import org.incendo.cloud.annotations.Argument;
import org.incendo.cloud.annotations.Command;
import org.incendo.cloud.annotations.CommandDescription;
import org.xcore.cloud.mindustry.selector.annotation.DenySelectors;
import org.xcore.plugin.cloud.XCoreSender;
import org.xcore.plugin.command.controller.CloudServerController;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.WarnData;
import org.xcore.plugin.service.FindService;
import org.xcore.plugin.service.moderation.ModerationActor;
import org.xcore.plugin.service.moderation.warn.IssuedWarn;
import org.xcore.plugin.service.moderation.warn.WarnOrder;
import org.xcore.plugin.service.moderation.warn.WarnService;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/** The console's {@code warn}, {@code unwarn} and {@code warns}. */
@Singleton
@RequiredArgsConstructor
public class ServerWarnController implements CloudServerController {
    private final WarnService warns;
    private final FindService find;
    private final Async async;

    @DenySelectors
    @Command("warn <target> <reason>")
    @CommandDescription("Warns a player by @Username, #ID, or UUID.")
    public void warn(XCoreSender sender,
                     @Argument(value = "target", description = "Player @Username/#ID/UUID") String target,
                     @Argument(value = "reason", description = "Reason for the warn") @Greedy String reason) {
        var order = WarnOrder.command(ModerationActor.of(sender.actor()), reason);
        async.onMain(find.resolvePlayerDataAsync(target).thenCompose(player -> warns.warn(() -> player, order)), (result, error) -> {
            if (error != null) {
                Log.err("Warn failed", error);
            } else if (result.isSuccess()) {
                logIssued(result.getData().orElseThrow());
            } else {
                Log.err(result.getMessage().orElse("Warn failed"));
            }
        });
    }

    @Command("unwarn <warn>")
    @CommandDescription("Takes back an active warn. A mute or ban it led to stays.")
    public void unwarn(XCoreSender sender,
                       @Argument(value = "warn", description = "Warn number, e.g. W-12") String warn) {
        Integer warnId = WarnService.parseWarnId(warn);
        if (warnId == null) {
            Log.err("Give a warn number such as W-12 or 12.");
            return;
        }
        async.onMain(warns.revoke(warnId, ModerationActor.of(sender.actor())), (result, error) -> {
            if (error != null) {
                Log.err("Could not take back warn W-" + warnId, error);
            } else if (result.isSuccess()) {
                var revoked = result.getData().orElseThrow();
                Log.info("Took back warn W-@ of @; @ active left.", warnId, revoked.warn().name, revoked.activeWarns());
            } else {
                Log.err("No active warn W-@.", warnId);
            }
        });
    }

    /** A player and their active warns; the player is null when nobody was found. */
    private record Listing(PlayerData player, List<WarnData> warns) {
    }

    @DenySelectors
    @Command("warns <target>")
    @CommandDescription("Lists the active warns of a player.")
    public void warns(XCoreSender sender,
                      @Argument(value = "target", description = "Player @Username/#ID/UUID") String target) {
        var listing = find.resolvePlayerDataAsync(target).thenCompose(player -> player == null
                ? CompletableFuture.completedFuture(new Listing(null, List.of()))
                : warns.active(player.uuid).thenApply(found -> new Listing(player, found)));
        async.onMain(listing, (result, error) -> {
            if (error != null) {
                Log.err("Could not list warns", error);
            } else if (result.player() == null) {
                Log.err("Player not found");
            } else {
                Log.info("@ has @ active warns.", result.player().nickname, result.warns().size());
                result.warns().forEach(w -> Log.info("Warn W-@ by @ until @. Reason: @", w.warnId, w.adminName, w.expireDate, w.reason));
            }
        });
    }

    private static void logIssued(IssuedWarn issued) {
        Log.info("Warned @: W-@, @ active.", issued.warn().name, issued.warn().warnId, issued.activeWarns());
        var escalation = issued.escalation();
        if (escalation != null) {
            Log.info("Warn ladder: @ @, until @.", escalation.punishment(), escalation.outcome(), escalation.expiresAt());
        }
    }
}
