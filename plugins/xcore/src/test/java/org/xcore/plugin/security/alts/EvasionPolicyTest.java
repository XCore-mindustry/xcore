package org.xcore.plugin.security.alts;

import org.junit.jupiter.api.Test;
import org.xcore.plugin.config.AltsConfig.Mode;
import org.xcore.plugin.security.alts.AltLink.Kind;
import org.xcore.plugin.security.alts.AltLink.Strength;
import org.xcore.plugin.security.alts.EvasionPolicy.Action;
import org.xcore.plugin.security.alts.EvasionPolicy.BanRef;
import org.xcore.plugin.security.alts.EvasionPolicy.Rule;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class EvasionPolicyTest {
    static final Instant NOW = Instant.parse("2026-12-01T00:00:00Z");
    static final Map<String, BanRef> BANNED = Map.of("banned", new BanRef(7, null));

    static AltLink link(Set<Kind> kinds, Instant recentIp) {
        return new AltLink("banned", AltLinks.strength(kinds), kinds, List.of("a"), kinds.contains(Kind.IP) ? 1 : 0,
                recentIp, NOW, NOW, List.of("a"));
    }

    static Action decide(Set<Kind> kinds, Instant recentIp, boolean newAccount, Mode mode, boolean enforce) {
        var findings = EvasionPolicy.decide(List.of(link(kinds, recentIp)), BANNED, newAccount, mode, enforce, NOW);
        return EvasionPolicy.strongest(findings);
    }

    @Test
    void deviceLinkOfNewAccountIsDeniedUnderEnforce() {
        assertThat(decide(Set.of(Kind.DEVICE), Instant.EPOCH, true, Mode.ENFORCE, true)).isEqualTo(Action.DENY);
        assertThat(decide(Set.of(Kind.DISCORD), Instant.EPOCH, true, Mode.ENFORCE, true)).isEqualTo(Action.DENY);
        assertThat(decide(Set.of(Kind.CONFIRMED), Instant.EPOCH, true, Mode.ENFORCE, true)).isEqualTo(Action.DENY);
    }

    @Test
    void olderAccountIsOnlyReported() {
        assertThat(decide(Set.of(Kind.DEVICE), Instant.EPOCH, false, Mode.ENFORCE, true)).isEqualTo(Action.NOTIFY);
    }

    @Test
    void addressAloneNeverDenies() {
        Instant recent = NOW.minus(Duration.ofDays(2));
        assertThat(decide(Set.of(Kind.IP), recent, true, Mode.ENFORCE, true)).isEqualTo(Action.NOTIFY);
        assertThat(decide(Set.of(Kind.IP), recent, false, Mode.ENFORCE, true)).isEqualTo(Action.WATCH);
        assertThat(decide(Set.of(Kind.IP), NOW.minus(Duration.ofDays(30)), true, Mode.ENFORCE, true)).isEqualTo(Action.WATCH);
    }

    @Test
    void weakAndHouseholdLinksDoNothing() {
        assertThat(decide(Set.of(Kind.NET), Instant.EPOCH, true, Mode.ENFORCE, true)).isNull();
        assertThat(decide(Set.of(Kind.HOUSEHOLD), Instant.EPOCH, true, Mode.ENFORCE, true)).isNull();
    }

    @Test
    void modeAndKillSwitchCapTheAction() {
        assertThat(decide(Set.of(Kind.DEVICE), Instant.EPOCH, true, Mode.WATCH, true)).isEqualTo(Action.WATCH);
        assertThat(decide(Set.of(Kind.DEVICE), Instant.EPOCH, true, Mode.NOTIFY, true)).isEqualTo(Action.NOTIFY);
        assertThat(decide(Set.of(Kind.DEVICE), Instant.EPOCH, true, Mode.ENFORCE, false)).isEqualTo(Action.NOTIFY);
    }

    @Test
    void unbannedLinksAreIgnoredAndRulesAreReported() {
        var findings = EvasionPolicy.decide(List.of(link(Set.of(Kind.DEVICE, Kind.IP), NOW)), Map.of(), true,
                Mode.ENFORCE, true, NOW);
        assertThat(findings).isEmpty();
        var found = EvasionPolicy.decide(List.of(link(Set.of(Kind.DEVICE, Kind.IP), NOW)), BANNED, true,
                Mode.ENFORCE, true, NOW);
        assertThat(found).singleElement().satisfies(finding -> {
            assertThat(finding.rule()).isEqualTo(Rule.DEVICE);
            assertThat(finding.banId()).isEqualTo(7);
            assertThat(finding.signals()).contains("device", "ip");
        });
        assertThat(AltLinks.strength(Set.of(Kind.DEVICE, Kind.IP))).isEqualTo(Strength.DEFINITIVE);
    }
}
