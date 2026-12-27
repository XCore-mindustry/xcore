package org.xcore.plugin.service.moderation;

import org.jspecify.annotations.Nullable;
import org.xcore.plugin.service.TimeService;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * How long a ban given by staff lasts: up to {@link #MAX_DAYS} days, or forever.
 *
 * @param duration null for a permanent ban, as {@link ModerationService} takes it
 */
public record BanTerm(@Nullable Duration duration) {
    /** The longest ban with a term. Anything longer has to be permanent. The Discord bot and AdminTools use the same limit. */
    public static final int MAX_DAYS = 1000;
    /** What staff type for a permanent ban. */
    public static final String PERMANENT_WORD = "perm";
    public static final BanTerm PERMANENT = new BanTerm(null);
    /** The message for a term {@link #parse} refused; takes {@link #errorArgs}. */
    public static final String ERROR_KEY = "error-wrong-ban-period";

    /** The whole term, as {@code TimeService} skips what it does not know: it reads {@code 1mo} as one minute. */
    private static final Pattern TERM = Pattern.compile("\\d+|(\\d+[smhdwy])+");
    /** As in the ban menu and AdminTools. The pattern overflows the stack on thousands of characters, which a packet can hold. */
    private static final int MAX_LENGTH = 64;
    private static final Set<String> PERMANENT_WORDS = Set.of(PERMANENT_WORD, "permanent");

    /** Reads {@code 1d}, {@code 12h}, {@code 30} (days) or {@code perm}; null for anything else and for a term out of range. */
    public static @Nullable BanTerm parse(@Nullable String text, TimeService time) {
        if (text == null) return null;
        String term = text.strip().toLowerCase();
        if (PERMANENT_WORDS.contains(term)) return PERMANENT;
        if (term.length() > MAX_LENGTH || !TERM.matcher(term).matches()) return null;
        try {
            Instant period = time.parsePeriod(term, TimeUnit.DAYS);
            if (period == null) return null;
            Duration duration = Duration.ofMillis(period.toEpochMilli());
            return duration.isPositive() && duration.compareTo(Duration.ofDays(MAX_DAYS)) <= 0 ? new BanTerm(duration) : null;
        } catch (ArithmeticException | NumberFormatException tooLong) {
            return null;
        }
    }

    public boolean permanent() {
        return duration == null;
    }

    public static Map<String, Object> errorArgs() {
        return Map.of("days", Integer.toString(MAX_DAYS));
    }
}
