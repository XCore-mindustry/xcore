package org.xcore.plugin.model.enums;

import java.util.Optional;

public enum Feature {
    RTV("rtv"),
    VNW("vnw"),
    /** The connection ledger: recording, join checks and lookups. */
    ALTS("alts"),
    /** Only keeping evaders out: with it disabled the ledger still records and notifies. */
    ALTS_ENFORCE("alts-enforce"),
    /** Unit and block states and build plans are sent a part each tick instead of everything to everyone in one tick. */
    SPREAD_SYNC("spread-sync");

    private final String key;

    Feature(String key) {
        this.key = key;
    }

    public String key() {
        return key;
    }

    public static Optional<Feature> fromKey(String key) {
        if (key == null) return Optional.empty();
        for (Feature f : values()) {
            if (f.key.equalsIgnoreCase(key)) return Optional.of(f);
        }
        return Optional.empty();
    }
}
