package org.xcore.plugin.security.alts;

import org.junit.jupiter.api.Test;
import org.xcore.plugin.model.BanData;
import org.xcore.plugin.model.PlayerData;
import org.xcore.protocol.generated.messages.moderation.ModerationAltsResponseV1Status;
import org.xcore.protocol.generated.shared.AltsLinkV1Strength;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class AltsProtocolTest {
    static final Instant NOW = Instant.parse("2026-12-01T00:00:00Z");

    static PlayerData player(String uuid, int pid, String name) {
        var data = new PlayerData();
        data.uuid = uuid;
        data.pid = pid;
        data.nickname = name;
        data.totalPlayTime = 30;
        return data;
    }

    static AltLink link(String uuid) {
        return new AltLink(uuid, AltLink.Strength.DEFINITIVE, Set.of(AltLink.Kind.DEVICE, AltLink.Kind.IP),
                List.of("mini-pvp"), 2, NOW, NOW, NOW, List.of("mini-pvp"));
    }

    @Test
    void foundCarriesPidsNamesAndBansButNoUuid() {
        var ban = BanData.builder().uuid("alt-uuid").build();
        ban.banId = 12;
        var known = new AltLookupService.Entry(link("alt-uuid"), player("alt-uuid", 77, "[red]Evader"), ban, true);
        var unknown = new AltLookupService.Entry(link("ghost-uuid"), null, null, false);
        var report = new AltLookupService.Report(player("me-uuid", 5, "Me"), List.of(), List.of(known, unknown), 1, false);

        var response = AltsProtocol.found("mini-pvp", "r1", report);

        assertThat(response.status()).isEqualTo(ModerationAltsResponseV1Status.FOUND);
        assertThat(response.subject().playerPid()).isEqualTo(5);
        var first = response.links().getFirst();
        assertThat(first.account().playerName()).isEqualTo("Evader");
        assertThat(first.strength()).isEqualTo(AltsLinkV1Strength.DEFINITIVE);
        assertThat(first.kinds()).containsExactly("device", "ip");
        assertThat(first.banned()).isTrue();
        assertThat(first.banId()).isEqualTo(12);
        assertThat(response.links().get(1).banned()).isNull();
        assertThat(first.flagged()).isTrue();
        assertThat(response.links().get(1).account().playerName()).isEqualTo("?");
        assertThat(response.toPayload().toString()).doesNotContain("alt-uuid", "ghost-uuid", "me-uuid");
    }

    @Test
    void emptyAnswersHaveNoSubject() {
        var response = AltsProtocol.empty("mini-pvp", "r1", ModerationAltsResponseV1Status.DISABLED);
        assertThat(response.subject()).isNull();
        assertThat(response.links()).isEmpty();
    }
}
