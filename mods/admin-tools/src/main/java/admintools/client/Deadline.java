package admintools.client;

import java.util.function.LongSupplier;

/** One timed action on a {@link ClientSession}. It runs once, unless it is cancelled or the session resets first. */
public final class Deadline {
    private final long at;
    private final LongSupplier now;
    private Runnable action;

    Deadline(long at, LongSupplier now, Runnable action) {
        this.at = at;
        this.now = now;
        this.action = action;
    }

    /** True until the action runs or is cancelled. */
    public boolean pending() {
        return action != null;
    }

    public void cancel() {
        action = null;
    }

    /**
     * Runs the action now if its time has come, so a caller can check a deadline between ticks.
     *
     * @return true once the deadline is over: its action ran, now or earlier, or it was cancelled
     */
    public boolean over() {
        if (action == null) return true;
        if (now.getAsLong() < at) return false;
        Runnable run = action;
        action = null;
        run.run();
        return true;
    }

    /** Cancels a deadline that may not exist. Always returns null, for {@code timer = Deadline.cancel(timer)}. */
    public static Deadline cancel(Deadline deadline) {
        if (deadline != null) deadline.cancel();
        return null;
    }
}
