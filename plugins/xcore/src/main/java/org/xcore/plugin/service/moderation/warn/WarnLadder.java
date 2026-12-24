package org.xcore.plugin.service.moderation.warn;

import jakarta.inject.Singleton;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.common.PLog;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.config.WarnsConfig;
import org.xcore.plugin.service.TimeService;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * The policy on warns from {@code [moderation.warns]}: how long one counts, and which punishment
 * follows how many. Without steps, warns never punish anybody by themselves.
 */
@Singleton
public class WarnLadder {
    private static final String PERMANENT = "permanent";

    public enum Punishment {MUTE, BAN}

    /** @param duration null for a permanent ban */
    public record Step(int warns, Punishment punishment, @Nullable Duration duration) {
    }

    private final Duration activeFor;
    private final List<Step> steps;

    public WarnLadder(TomlSecretsConfig secrets, TimeService time) {
        WarnsConfig config = secrets.moderation.warns;
        activeFor = Duration.ofDays(config.activeDays);
        steps = usable(config.steps, time);
    }

    /** How long a new warn counts. */
    public Duration activeFor() {
        return activeFor;
    }

    /**
     * The highest step this many active warns reach. A warn between two steps repeats the lower
     * one: with steps at 3 and 5, the fourth warn gives the punishment of the third again.
     */
    public Optional<Step> stepFor(int activeWarns) {
        return steps.stream().filter(step -> step.warns() <= activeWarns).max(Comparator.comparingInt(Step::warns));
    }

    private static List<Step> usable(List<WarnsConfig.Step> configured, TimeService time) {
        var steps = new ArrayList<Step>();
        for (var entry : configured) {
            Step step = parse(entry, time);
            if (step == null) {
                PLog.warnTag("Config", "moderation.warns: skipped the step at @ warns: action '@', duration '@'",
                        entry.warns, entry.action, entry.duration);
            } else {
                steps.add(step);
            }
        }
        return List.copyOf(steps);
    }

    private static @Nullable Step parse(WarnsConfig.Step entry, TimeService time) {
        Punishment punishment = switch (entry.action.trim().toLowerCase(Locale.ROOT)) {
            case "mute" -> Punishment.MUTE;
            case "ban" -> Punishment.BAN;
            default -> null;
        };
        if (entry.warns < 1 || punishment == null) return null;
        if (punishment == Punishment.BAN && PERMANENT.equalsIgnoreCase(entry.duration.trim())) {
            return new Step(entry.warns, punishment, null);
        }
        Instant period = time.parsePeriod(entry.duration, TimeUnit.DAYS);
        return period == null || period.toEpochMilli() <= 0
                ? null
                : new Step(entry.warns, punishment, Duration.ofMillis(period.toEpochMilli()));
    }
}
