package org.xcore.plugin.command.controller.server;

import arc.struct.Seq;
import arc.util.Log;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.incendo.cloud.annotation.specifier.Greedy;
import org.incendo.cloud.annotations.Argument;
import org.incendo.cloud.annotations.Command;
import org.incendo.cloud.annotations.CommandDescription;
import org.xcore.cloud.mindustry.selector.annotation.DenySelectors;
import org.xcore.plugin.cloud.XCoreSender;
import org.xcore.plugin.cloud.annotation.DefaultUnit;
import org.xcore.plugin.command.controller.CloudServerController;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.database.repository.BanDataRepository;
import org.xcore.plugin.model.BanData;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.service.moderation.BanTerm;
import org.xcore.plugin.service.moderation.ModerationActor;
import org.xcore.plugin.service.moderation.ModerationResult;
import org.xcore.plugin.service.moderation.ModerationService;
import org.xcore.plugin.service.FindService;

import java.time.Duration;
import java.time.ZoneId;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static mindustry.Vars.netServer;
import static org.xcore.plugin.common.TextUtils.deepEquals;
import static org.xcore.plugin.common.TextUtils.equalsNonEmpty;

@Singleton
@RequiredArgsConstructor
public class ServerModerationController implements CloudServerController {

    private final ModerationService moderationService;
    private final BanDataRepository banDataRepository;
    private final FindService find;
    private final Async async;

    @DenySelectors
    @Command("tempban <target> <period> [reason]")
    @CommandDescription("Bans a player by Name, @Username, #PID, UUID, or IP, for a time or permanently.")
    public void tempBan(XCoreSender sender,
                        @Argument(value = "target", description = "Player Name/@Username/#ID/UUID/IP") String arg,
                        @Argument(value = "period", description = "Duration up to " + BanTerm.MAX_DAYS + "d (e.g. 1d, 30m), or perm") BanTerm period,
                        @Argument(value = "reason", description = "Reason for the ban") @Greedy String reason) {

        var actor = ModerationActor.of(sender.actor());
        async.onMain(find.resolvePlayerDataAsync(arg), (targetData, error) -> {
            if (error != null) {
                Log.err("Ban failed");
                Log.err(error);
                return;
            }
            String uuid = null;
            String ip = null;
            String name = "Unknown";

            // Administration is game-thread state: read here, between the lookup and the ban.
            if (targetData != null) {
                uuid = targetData.uuid;
                name = targetData.nickname;
                var info = netServer.admins.getInfoOptional(uuid);
                ip = (info != null && info.lastIP != null) ? info.lastIP : targetData.ip;
            } else {
                var info = netServer.admins.getInfoOptional(arg);
                if (info != null) {
                    uuid = arg;
                    ip = info.lastIP;
                    name = info.lastName;
                } else {
                    ip = arg;
                }
            }

            log(moderationService.banUuidOrIp(uuid, ip, name, actor, reason, period.duration()), "Ban failed",
                    ban -> Log.info(ban.expireDate == null ? "Banned @ permanently" : "Banned @ until @", ban.name, ban.expireDate));
        });
    }

    @Command("tempunban <type> <value>")
    @CommandDescription("Unbans a temporary ban.")
    public void tempUnban(XCoreSender sender,
                          @Argument(value = "type", description = "Identifier type: uuid/uid, ip, id, username") String type,
                          @Argument(value = "value", description = "The identifier value") String value) {

        var actor = ModerationActor.of(sender.actor());
        String kind = type.toLowerCase();
        String ip = kind.equals("ip") ? value : null;
        CompletionStage<String> targetUuid = switch (kind) {
            case "uuid", "uid" -> CompletableFuture.completedFuture(value);
            case "ip" -> CompletableFuture.completedFuture(null);
            case "id", "pid" -> find.resolvePlayerDataAsync(value.startsWith("#") ? value : "#" + value)
                    .thenApply(ServerModerationController::uuidOf);
            case "user", "username" -> find.resolvePlayerDataAsync(value.startsWith("@") ? value : "@" + value)
                    .thenApply(ServerModerationController::uuidOf);
            default -> find.resolvePlayerDataAsync(value).thenApply(ServerModerationController::uuidOf);
        };
        var unban = targetUuid.thenCompose(uuid -> moderationService.unbanUuidOrIp(uuid, ip, actor));
        async.onMain(unban, (result, error) -> {
            if (error != null) {
                Log.err("Unban failed");
                Log.err(error);
            } else if (result.isSuccess()) {
                // "Unbanned: UUID=... / IP=...", with the UUID the lookup found.
                Log.info(result.getMessage().orElse("Unbanned"));
            } else {
                Log.err(result.getMessage().orElse("Unban failed"));
            }
        });
    }

    private static String uuidOf(PlayerData data) {
        return data != null ? data.uuid : null;
    }

    @Command("unbanip <ban>")
    @CommandDescription("Lifts only the IP of a ban; the banned UUID stays banned.")
    public void unbanIp(XCoreSender sender,
                        @Argument(value = "ban", description = "Ban number, e.g. B-123") String ban) {
        Integer banId = ModerationService.parseBanId(ban);
        if (banId == null) {
            Log.err("Give a ban number such as B-123 or 123.");
            return;
        }
        async.onMain(moderationService.releaseBanIp(banId, ModerationActor.of(sender.actor())), (result, error) -> {
            if (error != null) {
                Log.err("Could not release the IP of ban B-@: @", banId, error.getMessage());
            } else if (result.isSuccess()) {
                Log.info(result.getMessage().orElse("Released the IP of ban B-" + banId));
            } else {
                Log.err("Could not release the IP of ban B-@: @", banId, result.getMessage().orElse("unknown error"));
            }
        });
    }

    @Command("tempbans [search]")
    @CommandDescription("Lists active temporary bans.")
    public void tempBans(XCoreSender sender,
                         @Argument(value = "search", description = "Filter by Name/UUID/IP") String q) {

        async.supply(banDataRepository::findAll).thenMain((found, error) -> {
            if (error != null) {
                Log.err("Could not list temporary bans", error);
                return;
            }
            Seq<BanData> bans = Seq.with(found);
            if (q != null && !q.isBlank()) {
                bans = bans.select(b -> deepEquals(b.name, q) || equalsNonEmpty(b.ip, q) || equalsNonEmpty(b.uuid, q));
            }
            bans.each(b -> Log.info("Ban B-@: @ (@ / @) until @. Reason: @", b.banId, b.name, b.uuid, b.ip,
                    b.expireDate != null ? b.expireDate.atZone(ZoneId.systemDefault()).toLocalDateTime() : "Permanent", b.reason));
        });
    }

    @DenySelectors
    @Command("mute <target> <period> [reason]")
    @CommandDescription("Mutes a player by @Username, #ID, or UUID.")
    public void mute(XCoreSender sender,
                     @Argument(value = "target", description = "Player @Username/#ID/UUID") String target,
                     @Argument(value = "period", description = "Duration (e.g. 1h, 30m)") @DefaultUnit(TimeUnit.HOURS) Duration period,
                     @Argument(value = "reason", description = "Reason for the mute") @Greedy String reason) {

        var actor = ModerationActor.of(sender.actor());
        log(find.resolvePlayerDataAsync(target)
                        .thenCompose(data -> moderationService.mute(() -> data, actor, reason, period)),
                "Mute failed", mute -> Log.info("Muted @ for @ minutes.", mute.name, period.toMinutes()));
    }

    @DenySelectors
    @Command("unmute <target>")
    @CommandDescription("Unmutes a player by @Username, #ID, or UUID.")
    public void unmute(XCoreSender sender,
                       @Argument(value = "target", description = "Player @Username/#ID/UUID") String target) {

        var actor = ModerationActor.of(sender.actor());
        log(find.resolvePlayerDataAsync(target).thenCompose(data -> moderationService.unmute(() -> data, actor)),
                "Unmute failed", data -> Log.info("Unmuted @", data.nickname));
    }

    /** Back on the game thread, logs how the action went. */
    private <T> void log(CompletionStage<ModerationResult<T>> action, String failure, Consumer<T> onSuccess) {
        async.onMain(action, (result, error) -> {
            if (error != null) {
                Log.err(failure);
                Log.err(error);
            } else if (result.isSuccess()) {
                onSuccess.accept(result.getData().orElse(null));
            } else {
                Log.err(result.getMessage().orElse(failure));
            }
        });
    }
}
