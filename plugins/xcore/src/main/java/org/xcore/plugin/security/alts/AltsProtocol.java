package org.xcore.plugin.security.alts;

import org.jspecify.annotations.Nullable;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.PlayerPids;
import org.xcore.protocol.generated.messages.moderation.ModerationAltsResponseV1Status;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages.ModerationAltsResponseV1;
import org.xcore.protocol.generated.shared.AltsAccountV1;
import org.xcore.protocol.generated.shared.AltsLinkV1;
import org.xcore.protocol.generated.shared.AltsLinkV1Strength;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static arc.util.Strings.stripColors;

/** A lookup as the bot reads it: {@code moderation.alts.response}. */
public final class AltsProtocol {
    private AltsProtocol() {
    }

    public static ModerationAltsResponseV1 found(String server, String requestId, AltLookupService.Report report) {
        PlayerData subject = report.subject();
        AltsAccountV1 account = account(subject, report.servers(), report.firstSeen(), report.lastSeen());
        List<AltsLinkV1> links = new ArrayList<>();
        for (AltLookupService.Entry entry : report.entries()) links.add(link(entry));
        return new ModerationAltsResponseV1(server, requestId, ModerationAltsResponseV1Status.FOUND, account, links,
                report.sharedIpsSkipped(), report.truncated());
    }

    public static ModerationAltsResponseV1 empty(String server, String requestId, ModerationAltsResponseV1Status status) {
        return new ModerationAltsResponseV1(server, requestId, status, null, List.of(), null, null);
    }

    static AltsLinkV1 link(AltLookupService.Entry entry) {
        AltLink link = entry.link();
        PlayerData profile = entry.profile();
        AltsAccountV1 account = profile != null
                ? account(profile, link.servers(), link.firstSeen(), link.lastSeen())
                // No uuid leaves the plugin: Discord shows PIDs and names only.
                : new AltsAccountV1(null, "?", null, null, link.servers(), millis(link.firstSeen()), millis(link.lastSeen()));
        List<String> kinds = link.kinds().stream().map(kind -> kind.key).sorted().toList();
        var ban = entry.ban();
        return new AltsLinkV1(account, AltsLinkV1Strength.fromValue(link.strength().key), kinds,
                link.deviceServers().isEmpty() ? null : link.deviceServers(),
                link.sharedIps() > 0 ? link.sharedIps() : null,
                ban == null ? null : Boolean.TRUE,
                ban == null ? null : ban.banId,
                ban == null || ban.expireDate == null ? null : ban.expireDate.toEpochMilli(),
                entry.flagged() ? Boolean.TRUE : null);
    }

    static AltsAccountV1 account(PlayerData data, List<String> servers, @Nullable Instant first, @Nullable Instant last) {
        return new AltsAccountV1(PlayerPids.orNull(data.pid), stripColors(data.nickname == null ? "" : data.nickname), null,
                Math.max(0, data.totalPlayTime), servers, millis(first), millis(last));
    }

    private static long millis(@Nullable Instant at) {
        return at == null || at.isBefore(Instant.EPOCH) ? 0L : at.toEpochMilli();
    }
}
