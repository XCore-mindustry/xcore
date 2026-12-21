package org.xcore.plugin.model;

import java.util.List;

public class BanRequestData {
    public int pid;
    public String name;
    public String reason = "Not Specified", duration = "0";
    /**
     * Client to server: roll the target back once the ban succeeds. Only clients told {@code ModFeatures.BAN_ROLLBACK}
     * send it; older ones type {@code /rollback} instead.
     */
    public boolean rollback;
    /** The target's latest sanctions, newest first; only for admins who may read other players' audit. */
    public List<Past> history;

    public BanRequestData(int pid, String name) {
        this.pid = pid;
        this.name = name;
    }

    public BanRequestData() {}

    /** One sanction from the audit trail; {@code duration} is in milliseconds and absent for kicks and warnings. */
    public static class Past {
        public String action, reason, admin;
        public Long duration;
        public long at;

        public Past(String action, String reason, String admin, Long duration, long at) {
            this.action = action;
            this.reason = reason;
            this.admin = admin;
            this.duration = duration;
            this.at = at;
        }
    }
}
