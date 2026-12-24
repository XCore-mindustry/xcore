package org.xcore.plugin.config;

import java.util.ArrayList;
import java.util.List;

/**
 * The {@code [moderation.warns]} section of {@code secrets.toml}: how long a warn counts and what
 * follows several of them. Shared by every server, so a warn weighs the same on the whole network.
 */
public class WarnsConfig {
    /** Days a warn counts after it was given. */
    public int activeDays = 30;
    /**
     * The warn ladder: what a player gets with this many active warns. Empty means a warn never
     * punishes anybody by itself. Checked by {@code WarnLadder}, which skips a step it cannot use.
     */
    public List<Step> steps = new ArrayList<>();

    public void normalize() {
        if (activeDays < 1 || activeDays > 3650) {
            activeDays = new WarnsConfig().activeDays;
        }
    }

    public static class Step {
        /** How many active warns it takes. */
        public int warns;
        /** {@code mute} or {@code ban}. */
        public String action = "";
        /** For example {@code 1d}, {@code 12h}; a ban can also be {@code permanent}. */
        public String duration = "";
    }
}
