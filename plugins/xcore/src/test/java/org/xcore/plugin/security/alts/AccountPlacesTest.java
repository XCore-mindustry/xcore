package org.xcore.plugin.security.alts;

import org.junit.jupiter.api.Test;
import org.xcore.plugin.security.alts.AccountPlaces.Verdict;
import org.xcore.plugin.security.alts.IdentityKeys.Keys;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AccountPlacesTest {
    private static final Instant NOW = Instant.parse("2026-12-29T00:00:00Z");
    private static final ConnectionRecord HOME = seen("pvp", "phone", "home", 60);

    private static ConnectionRecord seen(String server, String device, String ip, int daysAgo) {
        Instant first = NOW.minus(Duration.ofDays(daysAgo));
        return new ConnectionRecord("me", server, device, ip, "net-" + ip, "Me", first, first, 1, Set.of(), false);
    }

    private static ConnectionRecord origin(String device, String ip, int daysAgo) {
        Instant first = NOW.minus(Duration.ofDays(daysAgo));
        return new ConnectionRecord("me", "pvp", device, ip, "net-" + ip, "Me", first, first, 1, Set.of(), true);
    }

    private static Verdict judge(List<ConnectionRecord> records, String device, String ip) {
        return AccountPlaces.judge(records, new Keys(device, ip, "net-" + ip), "pvp", NOW);
    }

    @Test
    void theOwnersDeviceOrNetworkIsEnough() {
        assertThat(judge(List.of(HOME), "phone", "hotel")).isEqualTo(Verdict.KNOWN);
        assertThat(judge(List.of(HOME), "laptop", "home")).isEqualTo(Verdict.KNOWN);
        assertThat(AccountPlaces.judge(List.of(HOME), new Keys("laptop", "home-2", "net-home"), "pvp", NOW))
                .isEqualTo(Verdict.KNOWN);
    }

    @Test
    void anotherDeviceOnAnotherNetworkIsNot() {
        assertThat(judge(List.of(HOME), "stranger", "elsewhere")).isEqualTo(Verdict.NEW_DEVICE);
    }

    @Test
    void joiningAgainDoesNotMakeAPlaceKnown() {
        var records = List.of(seen("pvp", "stranger", "elsewhere", 1), HOME);
        assertThat(judge(records, "stranger", "elsewhere")).isEqualTo(Verdict.NEW_DEVICE);
        assertThat(judge(List.of(seen("pvp", "stranger", "elsewhere", 7), HOME), "stranger", "elsewhere"))
                .isEqualTo(Verdict.KNOWN);
    }

    @Test
    void aDeviceSaysNothingAboutAServerItWasNotSeenOn() {
        var elsewhere = List.of(seen("hub", "phone", "home", 60));
        assertThat(judge(elsewhere, "phone", "hotel")).isEqualTo(Verdict.NEW_PLACE);
        assertThat(judge(elsewhere, "other", "home")).isEqualTo(Verdict.KNOWN);
    }

    @Test
    void aPlaceReachedFromAKnownOneIsKnown() {
        // The phone moved house, then the laptop was first used there.
        var records = List.of(seen("pvp", "laptop", "new-home", 1), seen("pvp", "phone", "new-home", 2), HOME);
        assertThat(judge(records, "laptop", "cafe")).isEqualTo(Verdict.KNOWN);
    }

    @Test
    void aNewAccountIsKnownByItsFirstPlace() {
        var records = List.of(seen("pvp", "stranger", "elsewhere", 0), origin("phone", "home", 1));
        assertThat(judge(records, "phone", "home")).isEqualTo(Verdict.KNOWN);
        assertThat(judge(records, "stranger", "elsewhere")).isEqualTo(Verdict.NEW_DEVICE);
        assertThat(judge(List.of(), "phone", "home")).isEqualTo(Verdict.KNOWN);
    }

    @Test
    void droppingTheOldRecordsDoesNotMakeAPlaceKnown() {
        assertThat(judge(List.of(seen("pvp", "stranger", "elsewhere", 0)), "stranger", "elsewhere"))
                .isEqualTo(Verdict.NEW_PLACE);
        assertThat(judge(List.of(seen("pvp", "stranger", "elsewhere", 7)), "stranger", "elsewhere"))
                .isEqualTo(Verdict.KNOWN);
    }

    @Test
    void everyPlaceIsKnownWhileTheLedgerIsOff() {
        var settings = mock(AltsSettings.class);
        var connections = mock(ConnectionRepository.class);
        var places = new AccountPlaces(settings, IdentityKeysTest.keys("0123456789abcdef-secret"), connections);
        var place = new AccountPlaces.Place("me", "stranger", "203.0.113.7");
        assertThat(places.unknown(place, NOW)).isFalse();
        verifyNoInteractions(connections);

        when(settings.enabled()).thenReturn(true);
        when(settings.server()).thenReturn("pvp");
        when(connections.ofAccount(any())).thenReturn(List.of(HOME));
        assertThat(places.unknown(place, NOW)).isTrue();
    }
}
