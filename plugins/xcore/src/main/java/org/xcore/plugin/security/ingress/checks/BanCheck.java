package org.xcore.plugin.security.ingress.checks;

import com.ospx.flubundle.Bundle;
import arc.util.Log;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.net.NetConnection;
import mindustry.net.Packets.ConnectPacket;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.database.repository.BanDataRepository;
import org.xcore.plugin.model.BanData;
import org.xcore.plugin.security.alts.AltsGuard;
import org.xcore.plugin.security.alts.BanNotice;
import org.xcore.plugin.security.ingress.AccessResult;
import org.xcore.plugin.security.ingress.IngressCheck;

import java.time.Instant;

import static arc.util.Strings.stripColors;
import static com.ospx.flubundle.Bundle.args;
import static mindustry.Vars.netServer;

/**
 * Refuses banned players. Runs on an ingress executor, so the MongoDB lookup may block. Lifting an
 * expired ban writes to the administration registry, which the game thread owns, and is posted there.
 *
 * <p>With the alts ledger on, a refused connection is written down for later matching, and an account
 * flagged as a banned player's new one is refused with that ban's text while the ban holds.
 */
@Singleton
@RequiredArgsConstructor
public class BanCheck implements IngressCheck {

    private final BanDataRepository banDataRepository;
    private final Bundle bundle;
    private final TomlSecretsConfig secretsConfig;
    private final Async async;
    private final AltsGuard altsGuard;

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
            String usid = packet.usid;
            String name = stripColors(packet.name == null ? "" : packet.name);
            async.run(() -> altsGuard.recordRefused(uuid, usid, ip, name));

            // Runs off the game thread, so the resolver may read the player's selected language
            // from the database when it is not known yet.
            String reason = bundle.format(bundle.locale(packet), "tempban-content", BanNotice.of(
                    ban, ban.name, ban.pid, secretsConfig.externalLinks.discordUrl, Instant.now()));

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

        BanData root = heldByFlag(uuid);
        if (root != null) {
            String reason = bundle.format(bundle.locale(packet), "tempban-content", BanNotice.of(
                    root, packet.name, null, secretsConfig.externalLinks.discordUrl, Instant.now()));
            return new AccessResult.Denied(reason, false, 0);
        }

        return AccessResult.Allowed.INSTANCE;
    }

    /** A ledger outage lets the player in: the flag is a second line behind the ban itself. */
    private BanData heldByFlag(String uuid) {
        try {
            return altsGuard.heldBy(uuid);
        } catch (RuntimeException error) {
            Log.warn("Alts: could not read the flags of @: @", uuid, error.toString());
            return null;
        }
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
