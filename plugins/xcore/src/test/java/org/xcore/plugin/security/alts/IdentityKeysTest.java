package org.xcore.plugin.security.alts;

import org.junit.jupiter.api.Test;
import org.xcore.plugin.config.TomlSecretsConfig;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IdentityKeysTest {

    static IdentityKeys keys(String secret) {
        var config = new TomlSecretsConfig();
        config.moderation.alts.key = secret;
        return new IdentityKeys(config);
    }

    @Test
    void shortSecretTurnsTheLedgerOff() {
        IdentityKeys keys = keys("too-short");
        assertThat(keys.available()).isFalse();
        assertThatThrownBy(() -> keys.of("usid", "1.2.3.4")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void keysAreStableAndCarryTheKeyId() {
        IdentityKeys keys = keys("0123456789abcdef-secret");
        var first = keys.of("usid-1", "203.0.113.7");
        var again = keys.of("usid-1", "203.0.113.7");
        assertThat(first).isEqualTo(again);
        assertThat(first.device()).startsWith(keys.kid() + ":");
        assertThat(first.ip()).isEqualTo(keys.ipKey("203.0.113.7"));
        assertThat(first.ip()).doesNotContain("203.0.113.7");
    }

    @Test
    void kindsAreSeparated() {
        IdentityKeys keys = keys("0123456789abcdef-secret");
        assertThat(keys.hash("device", "x")).isNotEqualTo(keys.hash("ip", "x"));
    }

    @Test
    void anotherSecretGivesOtherKeys() {
        var a = keys("0123456789abcdef-secret").of("usid-1", "203.0.113.7");
        var b = keys("fedcba9876543210-secret").of("usid-1", "203.0.113.7");
        assertThat(a.device()).isNotEqualTo(b.device());
        assertThat(a.ip()).isNotEqualTo(b.ip());
    }

    @Test
    void privateAddressHasNoNetworkKey() {
        var keys = keys("0123456789abcdef-secret").of(null, "192.168.0.2");
        assertThat(keys.device()).isNull();
        assertThat(keys.ip()).isNotNull();
        assertThat(keys.net()).isNull();
    }
}
