package org.xcore.plugin.security.alts;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.xcore.plugin.config.AltsConfig;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.model.BanData;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.security.alts.EvasionPolicy.Action;
import org.xcore.plugin.security.alts.EvasionPolicy.BanRef;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * {@code alts-report}: what the ledger would do, for choosing a mode before turning on
 * {@code enforce}. Re-links a sample of recently seen accounts and runs the policy on them as if
 * the mode were {@code enforce}; nothing is written. Blocking and slow: console only.
 */
@Singleton
@RequiredArgsConstructor
public class AltsReport {
    /** Most accounts one report re-links. */
    static final int SAMPLE = 200;

    private final ConnectionRepository connections;
    private final AltsStore store;
    private final AltLookupService lookup;
    private final PlayerDataRepository players;
    private final AltsSettings settings;

    public List<String> build(int days, Instant now) {
        Instant since = now.minus(Duration.ofDays(days));
        List<ConnectionRecord> recent = connections.seenSince(since, 20_000);
        Set<String> accounts = new LinkedHashSet<>();
        for (ConnectionRecord record : recent) accounts.add(record.uuid());

        List<String> sample = accounts.stream().limit(SAMPLE).toList();
        Map<String, PlayerData> profiles = new HashMap<>();
        for (PlayerData data : players.findByUuids(sample)) profiles.put(data.uuid, data);

        Map<AltLink.Strength, Integer> strengths = new EnumMap<>(AltLink.Strength.class);
        Map<String, Integer> outcomes = new TreeMap<>();
        int linkedToBan = 0;
        int truncated = 0;
        for (String uuid : sample) {
            PlayerData data = profiles.get(uuid);
            var graph = lookup.graph(uuid, data == null ? null : data.discordId, now);
            if (graph.truncated()) truncated++;
            for (AltLink link : graph.links()) strengths.merge(link.strength(), 1, Integer::sum);
            Map<String, BanData> active = lookup.activeBans(graph.links());
            if (active.isEmpty()) continue;
            linkedToBan++;
            Map<String, BanRef> refs = new HashMap<>();
            active.forEach((banned, ban) -> {
                if (ban.banId != null) refs.put(banned, new BanRef(ban.banId, ban.expireDate));
            });
            boolean newAccount = data == null || data.totalPlayTime < settings.config().newAccountMinutes;
            Action action = EvasionPolicy.strongest(EvasionPolicy.decide(graph.links(), refs, newAccount,
                    AltsConfig.Mode.ENFORCE, true, now));
            if (action != null) outcomes.merge(action.key, 1, Integer::sum);
        }

        Map<String, Integer> flags = new TreeMap<>();
        for (AltsStore.Flag flag : store.flagsSince(since)) flags.merge(flag.rule() + "/" + flag.action().key, 1, Integer::sum);
        Map<String, Integer> marks = new TreeMap<>();
        for (AltMark mark : store.marksSince(since)) marks.merge(mark.kind().key, 1, Integer::sum);

        List<String> lines = new ArrayList<>();
        lines.add("Alts report, last " + days + " day(s). Mode " + settings.config().mode().key
                + (settings.enabled() ? "" : " (ledger off on this server)") + ".");
        lines.add("  Ledger: " + connections.count() + " records; " + accounts.size() + " account(s) seen in the period"
                + (recent.size() >= 20_000 ? " (first 20000 records only)" : "") + ".");
        lines.add("  Links of " + sample.size() + " sampled account(s): " + strengths(strengths) + ".");
        if (truncated > 0) {
            lines.add("  " + truncated + " sampled account(s) matched more records than one lookup reads: "
                    + "their links above may be incomplete.");
        }
        lines.add("  Linked to an active ban: " + linkedToBan + "; under enforce: " + counts(outcomes) + ".");
        lines.add("  Flags raised: " + counts(flags) + ".");
        lines.add("  Staff marks: " + counts(marks) + ". Each dismissed pair is a false link: "
                + "many of them mean the mode should stay below enforce.");
        return lines;
    }

    private static String strengths(Map<AltLink.Strength, Integer> counts) {
        if (counts.isEmpty()) return "none";
        List<String> parts = new ArrayList<>();
        counts.forEach((strength, count) -> parts.add(strength.key + " " + count));
        return String.join(", ", parts);
    }

    private static String counts(Map<String, Integer> counts) {
        if (counts.isEmpty()) return "none";
        List<String> parts = new ArrayList<>();
        counts.forEach((key, count) -> parts.add(key + " " + count));
        return String.join(", ", parts);
    }
}
