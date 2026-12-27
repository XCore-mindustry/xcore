package admintools.ban;

import java.util.List;

public record BanModel(Target target, Draft draft, String message) {
    static final List<String> DURATIONS = List.of("1h", "1d", "3d", "7d", "30d", BanDuration.PERMANENT);
    static final List<String> REASONS = List.of("1", "2", "3", "4", "5", "6");

    /** Shown instead of sending a permanent ban, until the admin confirms it with a button of its own. */
    static final String CONFIRM_PERMANENT = "admintools.ban.confirm_permanent";

    boolean confirming() {
        return CONFIRM_PERMANENT.equals(message);
    }

    public record Target(int pid, String name, String reason, String duration, List<Past> history) {
        public Target(int pid, String name, String reason, String duration) {
            this(pid, name, reason, duration, List.of());
        }
    }

    /** A sanction the server already gave the target; {@code duration} is null for kicks, warnings and permanent bans. */
    public record Past(String action, String reason, String admin, Long duration, long at) {}
    public record Draft(String reason, String duration, boolean rollback) {}

    public static BanModel open(Target target, String defaultReason) {
        boolean fresh = (target.reason() == null || "Not Specified".equals(target.reason()))
                && (target.duration() == null || "0".equals(target.duration()));
        var draft = fresh ? new Draft(defaultReason, "1d", false)
                : new Draft(target.reason() == null ? "" : target.reason(),
                        target.duration() == null ? "" : target.duration(), false);
        return new BanModel(target, draft, fresh ? null : "admintools.ban.retry");
    }
}
