package org.xcore.plugin.config;

import java.util.Locale;

/**
 * The {@code [moderation.alts]} section of {@code secrets.toml}: the connection ledger that links
 * accounts used by one person and flags new accounts of banned players. Shared by every server, so
 * the whole network runs one policy and keeps records for one retention. In every mode the ledger
 * also decides from where an account's Discord link may be changed, and which accounts share a vote
 * in a votekick.
 */
public class AltsConfig {
    /** Records connections and answers lookups. Without a usable {@link #key} it stays off. */
    public boolean enabled = false;
    /**
     * What a join that looks like a banned player's new account does: {@code watch} only records
     * the flag, {@code notify} also tells online staff and leaves a note in the audit, and
     * {@code enforce} also keeps the account out for as long as the ban it evades lasts.
     */
    public String mode = Mode.WATCH.key;
    /**
     * Secret for the keyed hashes of IPs and USIDs, at least 16 characters, the same on every
     * server. The ledger stores no IP or USID in the clear. Changing it starts connection matching
     * over; existing flags and staff marks stay, and a deny flag holds while its ban does.
     */
    public String key = "";
    /** Days a connection is kept after it was last seen, unless the account is under a ban. */
    public int retentionDays = 90;
    /** An IP used by more accounts than this within 30 days (a café, school or mobile carrier) links nobody. */
    public int sharedIpAccounts = 8;
    /** An account with less play time than this counts as new: only new accounts are kept out. */
    public int newAccountMinutes = 60;

    public void normalize() {
        AltsConfig defaults = new AltsConfig();
        if (Mode.parse(mode) == null) {
            mode = defaults.mode;
        }
        mode = Mode.parse(mode).key;
        if (retentionDays < 1 || retentionDays > 365) {
            retentionDays = defaults.retentionDays;
        }
        if (sharedIpAccounts < 1) {
            sharedIpAccounts = defaults.sharedIpAccounts;
        }
        if (newAccountMinutes < 0) {
            newAccountMinutes = defaults.newAccountMinutes;
        }
        if (key == null) {
            key = "";
        }
    }

    public Mode mode() {
        Mode parsed = Mode.parse(mode);
        return parsed == null ? Mode.WATCH : parsed;
    }

    public enum Mode {
        WATCH("watch"),
        NOTIFY("notify"),
        ENFORCE("enforce");

        public final String key;

        Mode(String key) {
            this.key = key;
        }

        public static Mode parse(String value) {
            if (value == null) return null;
            String normalized = value.trim().toLowerCase(Locale.ROOT);
            for (Mode mode : values()) {
                if (mode.key.equals(normalized)) return mode;
            }
            return null;
        }
    }
}
