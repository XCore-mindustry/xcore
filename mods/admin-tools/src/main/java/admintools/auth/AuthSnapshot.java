package admintools.auth;

/** A form never receives the device token, legacy password or a mutable transport packet. */
public record AuthSnapshot(Mode mode, String username, boolean passwordSet, boolean trusted, boolean remember,
                           boolean autoLogin, String linkCode, long remainingSeconds, String error) {
    public enum Mode { OFFLINE, WAITING, UNLINKED, REQUESTING_CODE, CODE, NO_ROLE, LOGIN, SENDING, ADMIN }
}
