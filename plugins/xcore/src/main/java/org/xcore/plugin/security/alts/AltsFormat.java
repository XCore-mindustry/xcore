package org.xcore.plugin.security.alts;

import org.xcore.plugin.model.BanData;
import org.xcore.plugin.model.PlayerPids;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static arc.util.Strings.stripColors;
import static com.ospx.flubundle.Bundle.args;

/** Turns a lookup into text: plain lines for the console, bundle arguments for players. */
public final class AltsFormat {
    private AltsFormat() {
    }

    /** {@code #12 Name} or the uuid when the account has no profile. */
    public static String account(AltLookupService.Entry entry) {
        Integer pid = entry.pid();
        return (pid == null ? "" : "#" + pid + " ") + stripColors(entry.name());
    }

    public static String kinds(AltLink link) {
        List<String> parts = new ArrayList<>();
        for (AltLink.Kind kind : AltLink.Kind.values()) {
            if (!link.has(kind)) continue;
            parts.add(switch (kind) {
                case DEVICE -> "device@" + String.join(",", link.deviceServers());
                case IP -> link.sharedIps() == 1 ? "ip" : "ip×" + link.sharedIps();
                default -> kind.key;
            });
        }
        return String.join(" + ", parts);
    }

    public static String ban(BanData ban) {
        return "B-" + (ban.banId == null ? "?" : ban.banId);
    }

    /** {@code 3d}, {@code 5h} or {@code 12m}: how long ago. */
    public static String ago(Instant at, Instant now) {
        Duration gap = Duration.between(at, now);
        if (gap.isNegative()) gap = Duration.ZERO;
        if (gap.toDays() > 0) return gap.toDays() + "d";
        if (gap.toHours() > 0) return gap.toHours() + "h";
        return Math.max(0, gap.toMinutes()) + "m";
    }

    /** The console's answer. */
    public static List<String> console(AltLookupService.Report report, Instant now) {
        List<String> lines = new ArrayList<>();
        var subject = report.subject();
        String who = (PlayerPids.isAssigned(subject.pid) ? "#" + subject.pid + " " : "") + stripColors(subject.nickname);
        lines.add("Linked accounts of " + who + " (" + subject.uuid + "): " + report.entries().size()
                + (report.lastSeen() == null ? ", no connections on record" : ", seen on " + String.join(",", report.servers())));
        for (var entry : report.entries()) {
            AltLink link = entry.link();
            lines.add("  " + link.strength().key + "  " + account(entry) + " (" + link.uuid() + ")  " + kinds(link)
                    + "  last " + ago(link.lastSeen(), now)
                    + (entry.ban() == null ? "" : "  BANNED " + ban(entry.ban()))
                    + (entry.flagged() ? "  FLAGGED" : ""));
        }
        if (report.sharedIpsSkipped() > 0) {
            lines.add("  " + report.sharedIpsSkipped() + " shared address(es) skipped: too many accounts use them");
        }
        if (report.truncated()) lines.add("  The ledger had more matches than one lookup reads; the oldest are not shown.");
        return lines;
    }

    /** Arguments of {@code alts-line} for one linked account. */
    public static Map<String, Object> line(AltLookupService.Entry entry, Instant now) {
        AltLink link = entry.link();
        return args(
                "strength", link.strength().key,
                "account", account(entry),
                "kinds", kinds(link),
                "ago", ago(link.lastSeen(), now),
                "banned", entry.ban() == null ? "false" : "true",
                "ban", entry.ban() == null ? "-" : ban(entry.ban()),
                "flagged", entry.flagged() ? "true" : "false"
        );
    }
}
