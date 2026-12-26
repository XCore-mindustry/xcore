package admintools.ban;

import java.util.regex.Pattern;

/**
 * What the form accepts as a term: {@link #PERMANENT}, or up to {@link #MAX_DAYS} days as the server reads it. The server
 * treats a bare integer as days. Require every component to be positive and consumed.
 */
final class BanDuration {
    private static final Pattern PART = Pattern.compile("([0-9]+)([smhdwy])");
    private static final Pattern DAYS = Pattern.compile("[0-9]+");

    /** What the server takes as a permanent ban. A server older than this refuses it and sends the form back. */
    static final String PERMANENT = "perm";
    /** The server's limit on a ban with a term. */
    static final int MAX_DAYS = 1000;

    private BanDuration() {}

    static boolean valid(String text) {
        if (text == null || text.isEmpty() || text.length() > 64) return false;
        if (text.equals(PERMANENT)) return true;
        if (DAYS.matcher(text).matches()) text += "d";
        var parts = PART.matcher(text);
        int end = 0;
        long millis = 0;
        try {
            while (parts.find()) {
                if (end != parts.start()) return false;
                end = parts.end();
                int amount = Integer.parseInt(parts.group(1));
                if (amount <= 0) return false;
                long seconds = switch (parts.group(2)) {
                    case "s" -> 1;
                    case "m" -> 60;
                    case "h" -> 3600;
                    case "d" -> 86400;
                    case "w" -> 7 * 86400;
                    case "y" -> 365 * 86400;
                    default -> throw new AssertionError();
                };
                millis = Math.addExact(millis, Math.multiplyExact(amount, seconds * 1000));
            }
            return end == text.length() && millis > 0 && millis <= MAX_DAYS * 86_400_000L;
        } catch (ArithmeticException | NumberFormatException invalid) {
            return false;
        }
    }
}
