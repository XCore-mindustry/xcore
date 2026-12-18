package org.xcore.plugin.security.alts;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.xcore.plugin.config.AltsConfig;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.model.enums.Feature;

/**
 * Whether the ledger runs, and how far it may go. The shared config turns it on for the network;
 * {@code disable-feature alts} and {@code disable-feature alts-enforce} stop it on one server at run time.
 */
@Singleton
@RequiredArgsConstructor
public class AltsSettings {
    private final TomlSecretsConfig secrets;
    private final TomlXcoreConfig config;
    private final IdentityKeys keys;

    /** Records connections and answers lookups. */
    public boolean enabled() {
        return config().enabled && keys.available() && !disabled(Feature.ALTS);
    }

    /** Whether a deny may stand, before the mode caps it. */
    public boolean enforceAllowed() {
        return !disabled(Feature.ALTS_ENFORCE);
    }

    /** Whether the handshake refuses flagged accounts. */
    public boolean enforcing() {
        return enabled() && config().mode() == AltsConfig.Mode.ENFORCE && enforceAllowed();
    }

    public AltsConfig config() {
        return secrets.moderation.alts;
    }

    public String server() {
        return config.server.name;
    }

    private boolean disabled(Feature feature) {
        return config.runtime.disabledFeatures.contains(feature.key());
    }
}
