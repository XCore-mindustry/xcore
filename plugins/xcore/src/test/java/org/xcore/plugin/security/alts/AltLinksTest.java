package org.xcore.plugin.security.alts;

import org.junit.jupiter.api.Test;
import org.xcore.plugin.security.alts.AltLink.Kind;
import org.xcore.plugin.security.alts.AltLink.Strength;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class AltLinksTest {
    static final Instant NOW = Instant.parse("2026-12-01T00:00:00Z");

    static ConnectionRecord record(String uuid, String server, String device, String ip, String net,
                                   Instant first, Instant last, Set<String> copresent) {
        return new ConnectionRecord(uuid, server, device, ip, net, uuid, first, last, 1, copresent, false);
    }

    static ConnectionRecord record(String uuid, String server, String device, String ip, String net, Instant at) {
        return record(uuid, server, device, ip, net, at, at, Set.of());
    }

    static AltLinks.Result links(List<ConnectionRecord> own, List<ConnectionRecord> others) {
        return links(own, others, Set.of(), Map.of());
    }

    static AltLinks.Result links(List<ConnectionRecord> own, List<ConnectionRecord> others, Set<String> discord,
                                 Map<String, AltMark.Kind> marks) {
        List<ConnectionRecord> all = new ArrayList<>(own);
        all.addAll(others);
        return AltLinks.links("me", own, others, crowd(all, NOW), 8, discord, marks);
    }

    /** What {@link ConnectionRepository#crowd} counts, over the records given. */
    static Map<String, Integer> crowd(List<ConnectionRecord> records, Instant now) {
        Instant since = now.minus(AltLinks.CROWD_WINDOW);
        Map<String, Set<String>> accounts = new HashMap<>();
        for (ConnectionRecord record : records) {
            if (record.lastSeen().isBefore(since)) continue;
            if (record.ip() != null) accounts.computeIfAbsent(record.ip(), k -> new HashSet<>()).add(record.uuid());
            if (record.net() != null) accounts.computeIfAbsent(record.net(), k -> new HashSet<>()).add(record.uuid());
        }
        Map<String, Integer> counts = new HashMap<>();
        accounts.forEach((key, set) -> counts.put(key, set.size()));
        return counts;
    }

    @Test
    void householdOnOneRecordCoversTheAddress() {
        var result = links(List.of(
                        record("me", "a", "d1", "ip1", null, NOW, NOW, Set.of("alt")),
                        record("me", "b", "d2", "ip1", null, NOW.minus(Duration.ofDays(2)), NOW.minus(Duration.ofDays(2)), Set.of())),
                List.of(record("alt", "b", "d9", "ip1", null, NOW.minus(Duration.ofDays(1)))));
        assertThat(result.links()).singleElement().satisfies(link -> {
            assertThat(link.strength()).isEqualTo(Strength.HOUSEHOLD);
            assertThat(link.kinds()).doesNotContain(Kind.IP);
        });
    }

    @Test
    void seenCountsEveryRecordOfALinkedAccount() {
        var result = links(List.of(record("me", "a", "d1", "ip1", null, NOW)),
                List.of(record("alt", "a", "d1", "ip9", null, NOW.minus(Duration.ofDays(3))),
                        record("alt", "c", "d7", "ip8", null, NOW.minus(Duration.ofDays(30)))));
        assertThat(result.links()).singleElement().satisfies(link -> {
            assertThat(link.servers()).containsExactly("a", "c");
            assertThat(link.firstSeen()).isEqualTo(NOW.minus(Duration.ofDays(30)));
        });
    }

    @Test
    void sameDeviceOnTheSameServerIsStrong() {
        var result = links(List.of(record("me", "a", "d1", "ip1", null, NOW)),
                List.of(record("alt", "a", "d1", "ip9", null, NOW.minus(Duration.ofDays(60)))));
        assertThat(result.links()).singleElement().satisfies(link -> {
            assertThat(link.strength()).isEqualTo(Strength.STRONG);
            assertThat(link.deviceServers()).containsExactly("a");
        });
    }

    @Test
    void sameDeviceKeyOnAnotherServerIsNoLink() {
        var result = links(List.of(record("me", "a", "d1", "ip1", null, NOW)),
                List.of(record("alt", "b", "d1", "ip9", null, NOW)));
        assertThat(result.links()).isEmpty();
    }

    @Test
    void deviceAndAddressTogetherAreDefinitive() {
        var result = links(List.of(record("me", "a", "d1", "ip1", null, NOW)),
                List.of(record("alt", "a", "d1", "ip1", null, NOW.minus(Duration.ofDays(1)))));
        assertThat(result.links()).singleElement().extracting(AltLink::strength).isEqualTo(Strength.DEFINITIVE);
    }

    @Test
    void addressIsMediumOnlyWithinTheWindow() {
        var close = links(List.of(record("me", "a", null, "ip1", null, NOW)),
                List.of(record("alt", "b", null, "ip1", null, NOW.minus(Duration.ofDays(3)))));
        assertThat(close.links()).singleElement().extracting(AltLink::strength).isEqualTo(Strength.MEDIUM);

        var far = links(List.of(record("me", "a", null, "ip1", null, NOW)),
                List.of(record("alt", "b", null, "ip1", null, NOW.minus(Duration.ofDays(20)))));
        assertThat(far.links()).isEmpty();
    }

    @Test
    void crowdedAddressLinksNobody() {
        List<ConnectionRecord> others = new ArrayList<>();
        for (int i = 0; i < 9; i++) others.add(record("p" + i, "a", null, "cafe", null, NOW.minus(Duration.ofHours(i))));
        var result = links(List.of(record("me", "a", null, "cafe", null, NOW)), others);
        assertThat(result.links()).isEmpty();
        assertThat(result.sharedIpsSkipped()).isEqualTo(1);
    }

    @Test
    void someoneOnlineFromTheSameAddressIsHousehold() {
        var result = links(List.of(record("me", "a", null, "ip1", null, NOW, NOW, Set.of("sibling"))),
                List.of(record("sibling", "a", null, "ip1", null, NOW.minus(Duration.ofHours(1)), NOW, Set.of())));
        assertThat(result.links()).singleElement().extracting(AltLink::strength).isEqualTo(Strength.HOUSEHOLD);
    }

    @Test
    void subnetIsWeak() {
        var result = links(List.of(record("me", "a", null, "ip1", "net1", NOW)),
                List.of(record("alt", "a", null, "ip2", "net1", NOW.minus(Duration.ofHours(5)))));
        assertThat(result.links()).singleElement().satisfies(link -> {
            assertThat(link.strength()).isEqualTo(Strength.WEAK);
            assertThat(link.kinds()).containsExactly(Kind.NET);
        });
    }

    @Test
    void discordAndStaffMarksApply() {
        var result = links(List.of(record("me", "a", "d1", "ip1", null, NOW)),
                List.of(record("dismissed", "a", "d1", "ip1", null, NOW)),
                Set.of("me", "linked"),
                Map.of("dismissed", AltMark.Kind.DISMISSED, "confirmed", AltMark.Kind.CONFIRMED));
        assertThat(result.links()).extracting(AltLink::uuid).containsExactly("confirmed", "linked");
        assertThat(result.links()).extracting(AltLink::strength).containsExactly(Strength.CONFIRMED, Strength.DEFINITIVE);
    }

    @Test
    void strongestComeFirst() {
        var result = links(List.of(record("me", "a", "d1", "ip1", "net1", NOW)), List.of(
                record("weak", "a", null, "ip3", "net1", NOW),
                record("medium", "a", null, "ip1", null, NOW),
                record("strong", "a", "d1", "ip2", null, NOW)));
        assertThat(result.links()).extracting(AltLink::uuid).containsExactly("strong", "medium", "weak");
    }
}
