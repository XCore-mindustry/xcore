package admintools.ban;

import java.util.List;

/** @param rollbackOffered whether this server can roll the target back, so the form offers it */
public record BanModel(Target target, Draft draft, String message, boolean rollbackOffered) {
    static final List<String> DURATIONS = List.of("1h", "1d", "3d", "7d", "30d");
    static final List<String> REASONS = List.of("1", "2", "3", "4", "5", "6");

    public record Target(int pid, String name, String reason, String duration, List<Past> history) {
        public Target(int pid, String name, String reason, String duration) {
            this(pid, name, reason, duration, List.of());
        }
    }

    /** A sanction the server already gave the target; {@code duration} is null for kicks and warnings. */
    public record Past(String action, String reason, String admin, Long duration, long at) {}
    public record Draft(String reason, String duration, boolean rollback) {}

    BanModel with(Draft draft, String message) {
        return new BanModel(target, draft, message, rollbackOffered);
    }

    public static BanModel open(Target target, String defaultReason, boolean rollbackOffered) {
        boolean fresh = (target.reason() == null || "Not Specified".equals(target.reason()))
                && (target.duration() == null || "0".equals(target.duration()));
        var draft = fresh ? new Draft(defaultReason, "1d", false)
                : new Draft(target.reason() == null ? "" : target.reason(),
                        target.duration() == null ? "" : target.duration(), false);
        return new BanModel(target, draft, fresh ? null : "admintools.ban.retry", rollbackOffered);
    }
}
