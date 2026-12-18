package org.xcore.plugin.security.alts;

import org.jspecify.annotations.Nullable;
import org.xcore.plugin.model.BanData;
import org.xcore.plugin.model.PlayerPids;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import static arc.util.Strings.stripColors;
import static com.ospx.flubundle.Bundle.args;

/** The arguments of {@code tempban-content}, the text a banned player is refused with. */
public final class BanNotice {
    private BanNotice() {
    }

    /**
     * @param nickname shown name; for an account kept out by a flag, its own name, not the banned one's
     * @param pid      shown PID, or {@code null} to show none
     */
    public static Map<String, Object> of(BanData ban, String nickname, @Nullable Integer pid, String discordUrl,
                                         Instant now) {
        // expireDate is null for a permanent ban, so the map must take nulls.
        Duration duration = ban.expireDate == null ? Duration.ZERO : Duration.between(now, ban.expireDate);
        return args(
                "nickname", stripColors(nickname == null ? "" : nickname),
                "banId", ban.banId == null ? "-" : "B-" + ban.banId,
                "pid", PlayerPids.isAssigned(pid) ? pid : "-",
                "adminName", stripColors(ban.adminName == null ? "" : ban.adminName),
                "reason", ban.reason == null ? "" : ban.reason,
                "duration", Math.max(0, duration.toSeconds()),
                "permanent", ban.expireDate == null ? "true" : "false",
                "expireDate", ban.expireDate,
                "discordUrl", discordUrl == null ? "" : discordUrl
        );
    }
}
