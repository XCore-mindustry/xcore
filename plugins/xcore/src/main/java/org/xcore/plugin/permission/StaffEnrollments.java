package org.xcore.plugin.permission;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.gen.Player;
import mindustry.net.NetConnection;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One-time invitations that let a single connection set the first staff password of its account.
 * <p>
 * A uuid proves nothing, since a modified client can send any, so an account with staff grants
 * and no password must not take the first password someone types. The console invites a player it
 * has identified, and the invitation is bound to that player's current connection and USID: only
 * that connection, within {@link #TTL}, can spend it. A disconnect makes it useless, and a new
 * invitation replaces the old one. There is no code to type: it would be sent to the very
 * connection that has to return it, and so prove nothing the binding does not.
 * <p>
 * Invitations live in memory: they are bound to a connection of this server, which a restart ends.
 */
@Singleton
@RequiredArgsConstructor
public class StaffEnrollments {
    public static final Duration TTL = Duration.ofMinutes(10);

    private final Clock clock;
    private final Map<String, Enrollment> byUuid = new ConcurrentHashMap<>();

    /** Invites {@code player}'s current connection, replacing any earlier invitation. */
    public void invite(Player player) {
        Objects.requireNonNull(player.con, "player is not connected");
        Instant now = clock.instant();
        byUuid.values().removeIf(enrollment -> !now.isBefore(enrollment.expiresAt()));
        byUuid.put(player.uuid(), new Enrollment(player.con, player.con.usid, now.plus(TTL)));
    }

    /** Whether {@code player} has an invitation waiting on this very connection. */
    public boolean pending(Player player) {
        return live(player) != null;
    }

    /** Spends the invitation if it is still live on this connection; true at most once. */
    public boolean consume(Player player) {
        Enrollment enrollment = live(player);
        return enrollment != null && byUuid.remove(player.uuid(), enrollment);
    }

    private Enrollment live(Player player) {
        if (player == null || player.con == null) return null;
        Enrollment enrollment = byUuid.get(player.uuid());
        if (enrollment == null) return null;
        boolean sameConnection = enrollment.connection() == player.con
                && player.con.isConnected()
                && Objects.equals(enrollment.usid(), player.con.usid);
        if (!sameConnection || !clock.instant().isBefore(enrollment.expiresAt())) {
            byUuid.remove(player.uuid(), enrollment);
            return null;
        }
        return enrollment;
    }

    private record Enrollment(NetConnection connection, String usid, Instant expiresAt) {
    }
}
