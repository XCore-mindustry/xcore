package org.xcore.plugin.security.ingress.checks;

import com.ospx.flubundle.Bundle;
import arc.util.Log;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.net.NetConnection;
import mindustry.net.Packets.ConnectPacket;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.database.repository.BanDataRepository;
import org.xcore.plugin.model.BanData;
import org.xcore.plugin.security.alts.AltsGuard;
import org.xcore.plugin.security.alts.BanNotice;
import org.xcore.plugin.security.ingress.AccessResult;
import org.xcore.plugin.security.ingress.IngressCheck;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static arc.util.Strings.stripColors;
import static com.ospx.flubundle.Bundle.args;
import static mindustry.Vars.netServer;

/**
 * Refuses banned players. Runs on an ingress executor, so the MongoDB lookup may block. The
 * administration registry belongs to the game thread: it is read in {@link #prepare}, and lifting an
 * expired ban, which writes to it, is posted there.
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
    private final TomlXcoreConfig xcoreConfig;

    /** The longest the flag read may take out of the handshake budget. */
    static final Duration FLAG_DEADLINE = Duration.ofMillis(300);
    /** What the flag read leaves of the handshake budget for everything else. */
    static final Duration BUDGET_MARGIN = Duration.ofMillis(100);

    @Override
    public AccessResult check(NetConnection con, ConnectPacket packet) {
        return check(con, packet, inRegistry(con, packet));
    }

    @Override
    public Callable<AccessResult> prepare(NetConnection con, ConnectPacket packet) {
        boolean inRegistry = inRegistry(con, packet);
        return () -> check(con, packet, inRegistry);
    }

    private static boolean inRegistry(NetConnection con, ConnectPacket packet) {
        return netServer.admins.isIPBanned(con.address)
                || netServer.admins.isSubnetBanned(con.address)
                || netServer.admins.isIDBanned(packet.uuid);
    }

    private AccessResult check(NetConnection con, ConnectPacket packet, boolean inRegistry) {
        long started = System.nanoTime();
        String uuid = packet.uuid;
        String ip = con.address;

        BanData ban = banDataRepository.find(uuid, ip);
        boolean expired = ban != null && ban.expired();
        if (expired) {
            // A ban that holds may stand beside the expired one, or be new.
            ban = banDataRepository.findActive(uuid, ip);
            if (ban == null) {
                // The registry write belongs on the game thread. It is posted before the row goes:
                // without the row nothing would tell a later join that the entry has expired.
                async.main(() -> {
                    netServer.admins.unbanPlayerID(uuid);
                    netServer.admins.unbanPlayerIP(ip);
                });
            }
            // The clean-up stays here so it happens even if the player disconnects before the game
            // thread next drains.
            banDataRepository.deleteExpired(uuid, ip);
        }

        if (ban != null) {
            banDataRepository.assignBanIdIfMissing(ban);
            recordRefused(uuid, packet, ip);

            // Runs off the game thread, so the resolver may read the player's selected language
            // from the database when it is not known yet.
            String reason = bundle.format(bundle.locale(packet), "tempban-content", BanNotice.of(
                    ban, ban.name, ban.pid, secretsConfig.externalLinks.discordUrl, Instant.now()));

            return new AccessResult.Denied(reason, false, 0);
        }

        // The registry was read before an expired ban was lifted, so it does not count then; the
        // flag gate below still does.
        if (!expired && inRegistry) {
            recordRefused(uuid, packet, ip);
            Integer pid = banDataRepository.findPlayerPid(uuid);
            String reason = bundle.format(bundle.locale(packet), "ban-content", args(
                    "nickname", stripColors(packet.name),
                    "pid", pid != null ? pid : "-",
                    "discordUrl", secretsConfig.externalLinks.discordUrl
            ));

            return new AccessResult.Denied(reason, false, 0);
        }

        BanData root = heldByFlag(uuid, started);
        if (root != null) {
            recordRefused(uuid, packet, ip);
            String reason = bundle.format(bundle.locale(packet), "tempban-content", BanNotice.of(
                    root, packet.name, null, secretsConfig.externalLinks.discordUrl, Instant.now()));
            return new AccessResult.Denied(reason, false, 0);
        }

        return AccessResult.Allowed.INSTANCE;
    }

    /** Writes a refused connection to the ledger in the background. Never throws. */
    private void recordRefused(String uuid, ConnectPacket packet, String ip) {
        String usid = packet.usid;
        String name = stripColors(packet.name == null ? "" : packet.name);
        try {
            async.run(() -> altsGuard.recordRefused(uuid, usid, ip, name));
        } catch (RuntimeException error) {
            Log.warn("Alts: the refused connection of @ was not queued: @", uuid, error.toString());
        }
    }

    /**
     * A ledger outage, or a read slower than its deadline, lets the player in: the flag is a second
     * line behind the ban itself and must not spend the handshake budget. The deadline is
     * {@link #FLAG_DEADLINE}, or what is left of the budget less {@link #BUDGET_MARGIN} if that is
     * less; the database reads give up at the same deadline, so a stalled one frees its thread.
     */
    private @Nullable BanData heldByFlag(String uuid, long started) {
        if (!altsGuard.enforcing()) return null;
        Duration deadline = flagDeadline(started);
        if (deadline.isZero()) {
            Log.warn("Alts: no handshake budget left to read the flags of @; letting them in", uuid);
            return null;
        }
        try {
            return async.supply(() -> altsGuard.heldBy(uuid, deadline)).future()
                    .get(deadline.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException error) {
            Log.warn("Alts: the flags of @ took longer than @ms; letting them in", uuid, deadline.toMillis());
            return null;
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            return null;
        } catch (ExecutionException | RuntimeException error) {
            Throwable cause = error instanceof ExecutionException && error.getCause() != null ? error.getCause() : error;
            Log.warn("Alts: could not read the flags of @: @", uuid, cause.toString());
            return null;
        }
    }

    Duration flagDeadline(long started) {
        Duration budget = Duration.ofMillis(xcoreConfig.server.ingressHandshakeBudgetMillis);
        Duration left = budget.minus(Duration.ofNanos(System.nanoTime() - started)).minus(BUDGET_MARGIN);
        // Whole milliseconds only: the driver reads a zero timeout as no timeout at all.
        if (left.toMillis() < 1) return Duration.ZERO;
        left = Duration.ofMillis(left.toMillis());
        return left.compareTo(FLAG_DEADLINE) < 0 ? left : FLAG_DEADLINE;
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
