package org.xcore.plugin.config;

import arc.util.Strings;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The {@code [pvp]} section of {@code xcore.toml}; read only by the server named {@code mini-pvp}. */
public class PvpConfig {
    public BalanceConfig balance = new BalanceConfig();

    public void normalize() {
        balance.normalize();
    }

    /** Rating-balanced teams and the win chances shown to players. */
    public static class BalanceConfig {
        /** Places players by rating when a map starts and when someone joins a running round. */
        public boolean enabled = true;
        /** Works the line-ups out and logs them, but leaves the teams as the game makes them. */
        public boolean shadow = false;
        /**
         * Line-ups whose win chances are at most this many points apart are left as the game makes
         * them: 10 keeps a 45% against 55% round as it is.
         */
        public int maxSpreadPercent = 10;
        /** A player with fewer rated matches than this in the season is spread by count, not by rating. */
        public int provisionalMatches = 5;
        /** Shows each team's chance to win in the HUD. */
        public boolean showOdds = true;
        /** A team that wins with a chance below this many percent is announced as an upset; 0 announces none. */
        public int upsetPercent = 35;
        /** Maps, by name, whose teams are left as the game makes them. Case and colours are ignored. */
        public List<String> excludedMaps = new ArrayList<>();

        public void normalize() {
            BalanceConfig defaults = new BalanceConfig();
            if (maxSpreadPercent < 0 || maxSpreadPercent > 100) {
                maxSpreadPercent = defaults.maxSpreadPercent;
            }
            if (provisionalMatches < 0) {
                provisionalMatches = defaults.provisionalMatches;
            }
            if (upsetPercent < 0 || upsetPercent > 50) {
                upsetPercent = defaults.upsetPercent;
            }
            if (excludedMaps == null) {
                excludedMaps = defaults.excludedMaps;
            }
        }

        /** Whether the map named {@code mapName} is left out of balancing. */
        public boolean excludes(String mapName) {
            if (mapName == null) return false;
            String name = key(mapName);
            return excludedMaps.stream().anyMatch(excluded -> excluded != null && key(excluded).equals(name));
        }

        private static String key(String name) {
            return Strings.stripColors(name).trim().toLowerCase(Locale.ROOT);
        }
    }
}
