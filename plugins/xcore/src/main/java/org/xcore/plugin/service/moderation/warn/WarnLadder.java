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
import java.util.regex.Pattern;

/**
 * The policy on warns from {@code [moderation.warns]}: how long one counts, and which punishment
 * follows how many. Without steps, warns never punish anybody by themselves.
 */
@Singleton
public class WarnLadder {
    private static final String PERMANENT = "permanent";
    /** The whole value, as {@code TimeService} skips what it does not know: it reads {@code 1mo} as one minute. */
    private static final Pattern DURATION = Pattern.compile("(\\d{1,6}[smhdwy])+|\\d{1,6}");
    private static final Duration LONGEST = Duration.ofDays(3650);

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
        Duration duration = parseDuration(entry.duration.trim().toLowerCase(Locale.ROOT), time);
        return duration == null ? null : new Step(entry.warns, punishment, duration);
    }

    private static @Nullable Duration parseDuration(String value, TimeService time) {
        if (!DURATION.matcher(value).matches()) return null;
        Instant period = time.parsePeriod(value, TimeUnit.DAYS);
        if (period == null) return null;
        Duration duration = Duration.ofMillis(period.toEpochMilli());
        return duration.isPositive() && duration.compareTo(LONGEST) <= 0 ? duration : null;
    }
}
