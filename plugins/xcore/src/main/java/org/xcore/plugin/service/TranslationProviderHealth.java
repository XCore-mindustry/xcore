package org.xcore.plugin.service;

import java.util.concurrent.TimeUnit;

/**
 * Remembers whether one provider works. After {@link #MAX_FAILURES} failures in a row it is resting
 * until it answers again, and may be tried once every {@link #TRIAL_INTERVAL_NANOS}.
 */
final class TranslationProviderHealth {

    static final int MAX_FAILURES = 3;
    static final long TRIAL_INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(30);

    private int failures;
    private long nextTrialAt;

    synchronized boolean isResting() {
        return failures >= MAX_FAILURES;
    }

    /** Hands the trial that is due to one caller only. */
    synchronized boolean takeTrial(long now) {
        if (!isResting() || now - nextTrialAt < 0) {
            return false;
        }

        nextTrialAt = now + TRIAL_INTERVAL_NANOS;
        return true;
    }

    /** Returns whether this answer ended a rest. */
    synchronized boolean recordAnswer() {
        boolean wasResting = isResting();
        failures = 0;
        return wasResting;
    }

    /** Returns whether this failure started a rest. */
    synchronized boolean recordFailure(long now) {
        if (isResting() || ++failures < MAX_FAILURES) {
            return false;
        }

        nextTrialAt = now + TRIAL_INTERVAL_NANOS;
        return true;
    }
}
