package org.xcore.plugin.security.alts;

import mindustry.gen.Player;
import mindustry.net.NetConnection;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.model.BanData;
import org.xcore.plugin.security.alts.AltLink.Kind;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

class OnlineLinksTest {
    static final Instant NOW = Instant.parse("2026-12-30T00:00:00Z");

    final AltsSettings settings = mock(AltsSettings.class);
    final OnlineLinks links = new OnlineLinks(settings);
    final Player one = player("one", "203.0.113.7");
    final Player two = player("two", "198.51.100.9");

    @BeforeEach
    void setUp() {
        when(settings.enabled()).thenReturn(true);
    }

    static Player player(String uuid, String address) {
        Player player = mock(Player.class);
        when(player.uuid()).thenReturn(uuid);
        player.con = mock(NetConnection.class, withSettings().useConstructor(address));
        return player;
    }

    static OnlineLinks.Links found(Map<String, BanData> bans, Instant recentIp, Kind... kinds) {
        var link = new AltLink("two", AltLinks.strength(Set.of(kinds)), Set.of(kinds), List.of(), 1, recentIp, NOW, NOW, List.of());
        return OnlineLinks.Links.of(new AltLookupService.Graph("one", List.of(), List.of(link), Set.of(), 0, false), bans, NOW);
    }

    static BanData ban(Instant until) {
        return BanData.builder().uuid("two").expireDate(until).build();
    }

    @Test
    void aLinkFoundAtOneJoinHoldsBothWaysAcrossAddresses() {
        assertThat(links.linked(one, two)).isFalse();

        for (Kind kind : List.of(Kind.IP, Kind.HOUSEHOLD, Kind.DEVICE, Kind.DISCORD, Kind.CONFIRMED)) {
            links.remember("one", found(Map.of(), NOW, kind));
            assertThat(links.linked(one, two)).as(kind.key).isTrue();
            assertThat(links.linked(two, one)).as(kind.key).isTrue();
        }

        links.forget("one");
        assertThat(links.linked(one, two)).isFalse();
    }

    @Test
    void aSubnetAloneLinksNobody() {
        links.remember("one", found(Map.of(), NOW, Kind.NET));
        assertThat(links.linked(one, two)).isFalse();
    }

    @Test
    void oneAddressLinksEvenWithTheLedgerOff() {
        when(settings.enabled()).thenReturn(false);
        assertThat(links.linked(one, player("two", "203.0.113.7"))).isTrue();
    }

    @Test
    void aSwitchedOffLedgerIsNotAsked() {
        links.remember("one", found(Map.of("two", ban(null)), NOW, Kind.DEVICE));
        when(settings.enabled()).thenReturn(false);

        assertThat(links.linked(one, two)).isFalse();
        assertThat(links.linkedToBanned(one)).isFalse();
    }

    @Test
    void aDismissedPairIsApartOnOneAddress() {
        links.remember("one", new OnlineLinks.Links(Set.of(), Set.of("two"), List.of()));
        Player sibling = player("two", "203.0.113.7");
        assertThat(links.linked(one, sibling)).isFalse();
        assertThat(links.linked(sibling, one)).isFalse();
    }

    @Test
    void onlyARecentAddressOrBetterTiesAnAccountToABan() {
        var bans = Map.of("two", ban(null));
        for (Kind kind : List.of(Kind.IP, Kind.DEVICE, Kind.DISCORD, Kind.CONFIRMED)) {
            links.remember("one", found(bans, NOW, kind));
            assertThat(links.linkedToBanned(one)).as(kind.key).isTrue();
        }
        for (Kind kind : List.of(Kind.HOUSEHOLD, Kind.NET)) {
            links.remember("one", found(bans, NOW, kind));
            assertThat(links.linkedToBanned(one)).as(kind.key).isFalse();
        }
        links.remember("one", found(bans, NOW.minus(Duration.ofDays(30)), Kind.IP));
        assertThat(links.linkedToBanned(one)).isFalse();
    }

    @Test
    void aBanThatRanOutNoLongerCounts() {
        links.remember("one", found(Map.of("two", ban(Instant.now().minusSeconds(60))), NOW, Kind.DEVICE));
        assertThat(links.linkedToBanned(one)).isFalse();
    }

    @Test
    void aJoinIsBeingCheckedUntilItIsAnsweredOrTakesTooLong() {
        assertThat(links.checking(one, NOW)).isFalse();

        links.checkStarted("one", NOW);
        assertThat(links.checking(one, NOW)).isTrue();
        assertThat(links.checking(one, NOW.plus(OnlineLinks.CHECK_LIMIT))).isFalse();

        links.remember("one", OnlineLinks.Links.NONE);
        assertThat(links.checking(one, NOW)).isFalse();

        links.checkStarted("one", NOW);
        links.checkFailed("one");
        assertThat(links.checking(one, NOW)).isFalse();
    }
}
