package org.xcore.plugin.security.ingress;

import mindustry.net.NetConnection;
import mindustry.net.Packets.ConnectPacket;

import java.util.concurrent.Callable;

/**
 * Interface for connection security checks.<br>
 *<br>
 * Priority system:<br>
 * - Negative priorities: Fast, synchronous checks (run first, sequentially, on the game thread)<br>
 * - Zero/Positive priorities: Potentially slow checks (can be parallelized). They run beside the game
 *   thread, which goes on ticking: read game state in {@link #prepare}, not in {@link #check}<br>
 *<br>
 * Lower priority number = runs earlier.<br>
 */
public interface IngressCheck {

    /**
     * Performs a security check on the incoming connection.<br>
     *
     * @param con The network connection
     * @param packet The connect packet with player info
     * @return AccessResult.Allowed if check passes, AccessResult.Denied if connection should be rejected
     */
    AccessResult check(NetConnection con, ConnectPacket packet);

    /**
     * Called on the game thread right before a slow check is started; the result is run off it.
     * Override it to read game state the check needs, such as {@code Administration}.
     */
    default Callable<AccessResult> prepare(NetConnection con, ConnectPacket packet) {
        return () -> check(con, packet);
    }

    /**
     * Whether a fast check is asked again once the slow checks are done, because its answer can
     * change while they run. It must then have no side effects when it allows.
     */
    default boolean repeatedOnAdmission() {
        return false;
    }

    /**
     * Priority determines execution order.<br>
     * Negative values run synchronously first (fast checks).<br>
     * Non-negative values may run in parallel (slow checks like API calls).<br>
     *
     * @return priority value (lower = earlier)
     */
    default int priority() {
        return 0;
    }

    /**
     * Whether this check can be safely run in parallel with other checks.<br>
     * Override to return false for checks that modify shared state.<br>
     *
     * @return true if check is thread-safe for parallel execution
     */
    default boolean isParallelizable() {
        return priority() >= 0;
    }

    /**
     * Posture to adopt when {@link #check} itself throws.<br>
     * <br>
     * Defaults to {@link FailureMode#FAIL_CLOSED}. An exception means the check reached no
     * verdict, so it never cleared the connection — treating that as "allowed" turns a broken
     * dependency into a moderation bypass, precisely when the server is most likely to be under
     * attack.<br>
     * <br>
     * Override to {@link FailureMode#FAIL_OPEN} only for checks that are local and pure — no
     * I/O and no shared mutable state — where a defect in the check itself is a correctness bug
     * rather than a security event, and locking every player out would be the worse outcome.
     *
     * @return how this check behaves when it throws (fail-closed by default)
     */
    default FailureMode failureMode() {
        return FailureMode.FAIL_CLOSED;
    }

    default String name() {
        return getClass().getSimpleName();
    }
}
