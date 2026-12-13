package org.xcore.plugin.concurrent;

import arc.Core;
import arc.util.Log;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/**
 * Tells whether the caller is on the game thread, which owns Mindustry's {@code Player},
 * {@code Groups}, {@code Vars}, {@code Administration} and {@code Call}. Touching them elsewhere
 * corrupts state later instead of failing at once.
 *
 * <ul>
 *   <li>{@link #require} throws. Use it where there is no correct off-thread behaviour.</li>
 *   <li>{@link #report} counts every violation and logs the first one per site, so a production
 *       server keeps serving. {@code -Dxcore.strictThreads=true}, which the tests use, makes it throw.</li>
 * </ul>
 *
 * <p>Without Arc there is no game thread and {@link #isGameThread} answers {@code true}: a green test
 * proves a thread rule only if it called {@link #setGameThreadOverride}.
 */
public final class GameThread {

    /**
     * The value {@code -Dxcore.strictThreads} was set to at startup. Tests override it
     * through {@link #setStrictOverride} so both policies are covered on either build.
     */
    public static final boolean STRICT_DEFAULT = Boolean.getBoolean("xcore.strictThreads");

    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();
    private static final ConcurrentHashMap<String, LongAdder> VIOLATIONS = new ConcurrentHashMap<>();

    private static volatile Boolean strictOverride;
    private static volatile Thread gameThreadOverride;
    private static volatile ViolationListener violationListener;

    private GameThread() {
    }

    /**
     * Notified on every violation, not just the first. Log-once is right for a human
     * reading a log, and wrong for a dashboard: a site firing once at startup and then
     * thousands of times under load looks identical to a site that fired once, unless the
     * repeats are counted somewhere.
     */
    @FunctionalInterface
    public interface ViolationListener {
        void onViolation(String site, String threadName);
    }

    /**
     * Installs the repeat counter sink, normally at startup. Kept as a listener so this
     * class stays free of a dependency on the metrics service.
     */
    public static void setViolationListener(ViolationListener listener) {
        violationListener = listener;
    }

    /**
     * Designates the game thread explicitly. Intended for tests that assert thread affinity
     * without booting Arc, and for the window between construction and Arc's boot. Pass
     * {@code null} to fall back to Arc's own answer.
     */
    public static void setGameThreadOverride(Thread thread) {
        gameThreadOverride = thread;
    }

    /** Whether a {@link #report} violation throws instead of logging. */
    public static boolean isStrict() {
        Boolean override = strictOverride;
        return override != null ? override : STRICT_DEFAULT;
    }

    /** Overrides strict mode for the current JVM. Pass {@code null} to restore the default. */
    static void setStrictOverride(Boolean strict) {
        strictOverride = strict;
    }

    /**
     * Whether the caller is on the game thread.
     *
     * <p>With no Arc booted and no explicit designation there is no game thread to be on, so
     * this reports {@code true}. That keeps every storage and configuration unit test
     * working without an engine, at the cost of the check being unverified there. Callers
     * that need a real answer in tests should set the override.
     */
    public static boolean isGameThread() {
        Thread override = gameThreadOverride;
        if (override != null) {
            return Thread.currentThread() == override;
        }
        var app = Core.app;
        if (app == null) {
            return true;
        }
        return app.isOnMainThread() || Thread.currentThread() == app.getMainThread();
    }

    /** Throws if the caller is not on the game thread. */
    public static void require(String site) {
        if (isGameThread()) {
            return;
        }
        throw new IllegalStateException("Expected the game thread at '" + site + "' but was '"
                + Thread.currentThread().getName() + "'");
    }

    /** Throws if {@code action} would not run on the game thread. */
    public static void require(String site, Runnable action) {
        require(site);
        action.run();
    }

    /**
     * Reports a violation of {@code site} without stopping the caller: every violation is
     * counted and handed to the {@linkplain #setViolationListener listener}, and the first
     * one per site is logged with a stack trace. Throws instead when
     * {@link #STRICT_DEFAULT} is set.
     */
    public static void report(String site) {
        if (isGameThread()) {
            return;
        }
        if (isStrict()) {
            require(site);
        }
        recordViolation(site);
        if (REPORTED.add(site)) {
            Log.err("[threads] Off the game thread at '@' on '@'. This races the tick loop.",
                    site, Thread.currentThread().getName());
            Log.err("[threads] Origin: @", new Exception(site));
        }
    }

    private static void recordViolation(String site) {
        VIOLATIONS.computeIfAbsent(site, ignored -> new LongAdder()).increment();
        ViolationListener listener = violationListener;
        if (listener != null) {
            try {
                listener.onViolation(site, Thread.currentThread().getName());
            } catch (RuntimeException | Error ex) {
                // A broken metrics sink must not take down whatever was being diagnosed.
                Log.err("[threads] Violation listener failed for '@'", site, ex);
            }
        }
    }

    /**
     * Runs {@code action} and reports if it was reached off the game thread.
     *
     * <p>The action still runs. Dropping it would hide the symptom behind a feature that
     * quietly stops working, which is harder to diagnose than the race this is meant to
     * surface, so this is a detector rather than a filter.
     */
    public static void report(String site, Runnable action) {
        report(site);
        action.run();
    }

    /** Whether {@code site} has already been reported. Visible for tests. */
    static boolean hasReported(String site) {
        return REPORTED.contains(site);
    }

    /** How many times {@code site} has been reported. Visible for tests. */
    static long violationCount(String site) {
        LongAdder counter = VIOLATIONS.get(site);
        return counter == null ? 0L : counter.sum();
    }

    /** Clears the reported set and its counters. Visible for tests. */
    static void resetReported() {
        REPORTED.clear();
        VIOLATIONS.clear();
    }
}
