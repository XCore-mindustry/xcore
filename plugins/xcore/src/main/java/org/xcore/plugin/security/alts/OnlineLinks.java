package org.xcore.plugin.security.alts;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.gen.Player;
import org.xcore.plugin.model.BanData;
import org.xcore.plugin.security.alts.AltLink.Kind;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What the ledger found about the players who are online, kept from their join so that nothing has
 * to read the database on the game thread. Game thread only.
 *
 * <p>Two players also count as linked while they are on one address, whatever the ledger says of
 * it: the ledger may be off, or have given up on an address that too many accounts use. Only a
 * pair that staff dismissed is told apart there.
 */
@Singleton
@RequiredArgsConstructor
public class OnlineLinks {
    /** How long a vote waits for the join check: a stalled database must not take votes away. */
    static final Duration CHECK_LIMIT = Duration.ofSeconds(5);

    private final AltsSettings settings;
    private final Map<String, Links> byUuid = new HashMap<>();
    /** When the join check that is still running began, by uuid. */
    private final Map<String, Instant> running = new HashMap<>();

    void checkStarted(String uuid, Instant at) {
        running.put(uuid, at);
    }

    void checkFailed(String uuid) {
        running.remove(uuid);
    }

    void remember(String uuid, Links links) {
        running.remove(uuid);
        byUuid.put(uuid, links);
    }

    void forget(String uuid) {
        running.remove(uuid);
        byUuid.remove(uuid);
    }

    /** Whether the player has just joined and the ledger has not answered yet. */
    public boolean checking(Player player, Instant now) {
        Instant started = running.get(player.uuid());
        return started != null && settings.enabled() && now.isBefore(started.plus(CHECK_LIMIT));
    }

    /** Whether the two look like one person: linked by more than a subnet, or on one address now. */
    public boolean linked(Player first, Player second) {
        Links one = of(first), other = of(second);
        if (one.dismissed().contains(second.uuid()) || other.dismissed().contains(first.uuid())) return false;
        return one.accounts().contains(second.uuid()) || other.accounts().contains(first.uuid())
                || sameAddress(first, second);
    }

    /** Whether the account was linked to a banned one, by more than a household or a subnet, and that ban still holds. */
    public boolean linkedToBanned(Player player) {
        return of(player).bans().stream().anyMatch(ban -> !ban.expired());
    }

    private Links of(Player player) {
        return settings.enabled() ? byUuid.getOrDefault(player.uuid(), Links.NONE) : Links.NONE;
    }

    private static boolean sameAddress(Player first, Player second) {
        return first.con != null && second.con != null && first.con.address != null
                && first.con.address.equals(second.con.address);
    }

    /**
     * @param accounts  accounts that share a device, an address, a household or a Discord account with this one
     * @param dismissed accounts staff said are other people
     * @param bans      active bans of the linked accounts, of those a join is checked against
     */
    record Links(Set<String> accounts, Set<String> dismissed, List<BanData> bans) {
        static final Links NONE = new Links(Set.of(), Set.of(), List.of());

        Links {
            accounts = Set.copyOf(accounts);
            dismissed = Set.copyOf(dismissed);
            bans = List.copyOf(bans);
        }

        static Links of(AltLookupService.Graph graph, Map<String, BanData> active, Instant now) {
            Set<String> accounts = new HashSet<>();
            List<BanData> bans = new ArrayList<>();
            for (AltLink link : graph.links()) {
                EvasionPolicy.Rule rule = EvasionPolicy.rule(link, now);
                if (rule != null || link.has(Kind.HOUSEHOLD)) accounts.add(link.uuid());
                BanData ban = active.get(link.uuid());
                if (ban != null && (rule == EvasionPolicy.Rule.DEVICE || rule == EvasionPolicy.Rule.RECENT_IP)) bans.add(ban);
            }
            return new Links(accounts, graph.dismissed(), bans);
        }
    }
}
