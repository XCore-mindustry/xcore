package org.xcore.plugin.service.moderation;

import org.jspecify.annotations.Nullable;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The number of a ban ({@code B-123}) or a warn ({@code W-123}) as staff type it. */
public final class SanctionNumber {
    // No "#": in the moderation commands "#123" is a player ID.
    private static final Pattern NUMBER = Pattern.compile("(?:([A-Za-z])-?)?([1-9][0-9]{0,9})");

    private SanctionNumber() {
    }

    /** {@code B-123}, {@code b123} or {@code 123} to 123 for the prefix {@code B}; anything else to null. */
    public static @Nullable Integer parse(char prefix, @Nullable String value) {
        if (value == null) {
            return null;
        }
        Matcher matcher = NUMBER.matcher(value.trim());
        if (!matcher.matches()) {
            return null;
        }
        String typed = matcher.group(1);
        if (typed != null && Character.toUpperCase(typed.charAt(0)) != prefix) {
            return null;
        }
        long number = Long.parseLong(matcher.group(2));
        return number <= Integer.MAX_VALUE ? (int) number : null;
    }
}
