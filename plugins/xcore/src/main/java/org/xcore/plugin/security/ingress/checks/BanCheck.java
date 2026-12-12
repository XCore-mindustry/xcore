package org.xcore.plugin.security.ingress.checks;

import com.ospx.flubundle.Bundle;
import jakarta.inject.Singleton;
import mindustry.net.NetConnection;
import mindustry.net.Packets.ConnectPacket;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.database.repository.BanDataRepository;
import org.xcore.plugin.model.BanData;
import org.xcore.plugin.model.PlayerPids;
import org.xcore.plugin.security.ingress.AccessResult;
import org.xcore.plugin.security.ingress.IngressCheck;

import java.time.Duration;
import java.time.Instant;

import static arc.util.Strings.stripColors;
import static com.ospx.flubundle.Bundle.args;
import static mindustry.Vars.netServer;

/**
 * Refuses banned players. Runs on an ingress executor, so the MongoDB lookup may block. Lifting an
 * expired ban writes to the administration registry, which the game thread owns, and is posted there.
 */
@Singleton
public class BanCheck implements IngressCheck {

    private final BanDataRepository banDataRepository;
    private final Bundle bundle;
    private final TomlSecretsConfig secretsConfig;
    private final Async async;

    public BanCheck(BanDataRepository banDataRepository, Bundle bundle, TomlSecretsConfig secretsConfig, Async async) {
        this.banDataRepository = banDataRepository;
        this.bundle = bundle;
        this.secretsConfig = secretsConfig;
        this.async = async;
    }

    @Override
    public AccessResult check(NetConnection con, ConnectPacket packet) {
        String uuid = packet.uuid;
        String ip = con.address;

        BanData ban = banDataRepository.find(uuid, ip);

        if (ban != null) {
            if (ban.expired()) {
                // Expired bans are lifted asynchronously: the connection is allowed either
                // way, so there is nothing to wait for and the registry write belongs on
                // the game thread. The row delete stays here so it happens even if the
                // player disconnects before the game thread next drains.
                async.main(() -> {
                    netServer.admins.unbanPlayerID(uuid);
                    netServer.admins.unbanPlayerIP(ip);
                });
                banDataRepository.delete(ban.uuid, ip);
                return AccessResult.Allowed.INSTANCE;
            }

            banDataRepository.assignBanIdIfMissing(ban);
            Duration duration = ban.expireDate == null ? Duration.ZERO : Duration.between(Instant.now(), ban.expireDate);

            // Runs off the game thread, so the resolver may read the player's selected language
            // from the database when it is not known yet.
            String reason = bundle.format(bundle.locale(packet), "tempban-content", args(
                    "nickname", stripColors(ban.name == null ? "" : ban.name),
                    "banId", ban.banId == null ? "-" : "B-" + ban.banId,
                    "pid", PlayerPids.isAssigned(ban.pid) ? ban.pid : "-",
                    "adminName", stripColors(ban.adminName == null ? "" : ban.adminName),
                    "reason", ban.reason == null ? "" : ban.reason,
                    "duration", Math.max(0, duration.toSeconds()),
                    "permanent", ban.expireDate == null ? "true" : "false",
                    "expireDate", ban.expireDate,
                    "discordUrl", secretsConfig.externalLinks.discordUrl
            ));

            return new AccessResult.Denied(reason, false, 0);
        }

        // Read off the game thread on purpose. Waiting for a tick here would stall every connection,
        // and a stall denies it, as this check fails closed. The only concurrent writer is the
        // expired-ban unban above, so the worst case is missing an unban that lands a frame later.
        if (netServer.admins.isIPBanned(ip) ||
                netServer.admins.isSubnetBanned(ip) ||
                netServer.admins.isIDBanned(uuid)) {

            Integer pid = banDataRepository.findPlayerPid(uuid);
            String reason = bundle.format(bundle.locale(packet), "ban-content", args(
                    "nickname", stripColors(packet.name),
                    "pid", pid != null ? pid : "-",
                    "discordUrl", secretsConfig.externalLinks.discordUrl
            ));

            return new AccessResult.Denied(reason, false, 0);
        }

        return AccessResult.Allowed.INSTANCE;
    }

    @Override
    public int priority() {
        return 0;
    }

    @Override
    public String name() {
        return "BanCheck";
    }
}
