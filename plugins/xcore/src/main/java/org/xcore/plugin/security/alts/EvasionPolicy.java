package org.xcore.plugin.security.alts;

import org.jspecify.annotations.Nullable;
import org.xcore.plugin.config.AltsConfig;
import org.xcore.plugin.security.alts.AltLink.Kind;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * What a join does when the account is linked to a banned one. Pure.
 *
 * <table>
 *   <tr><th>Link to a banned account</th><th>New account</th><th>Older account</th></tr>
 *   <tr><td>device, Discord or confirmed by staff</td><td>deny</td><td>notify</td></tr>
 *   <tr><td>ip used by the banned account within {@link #RECENT_IP}</td><td>notify</td><td>watch</td></tr>
 *   <tr><td>ip used longer ago</td><td>watch</td><td>watch</td></tr>
 *   <tr><td>household, subnet</td><td colspan="2">nothing</td></tr>
 * </table>
 * The mode caps the action: {@code watch} turns everything into watch, {@code notify} turns deny
 * into notify. A deny never comes from an address alone.
 */
public final class EvasionPolicy {
    public static final Duration RECENT_IP = Duration.ofDays(14);

    private EvasionPolicy() {
    }

    /**
     * @param bans          the active ban of each linked account that has one
     * @param newAccount    whether the joining account has less play time than the configured limit
     * @param enforceAllowed whether {@code alts-enforce} is not disabled at run time
     */
    public static List<Finding> decide(List<AltLink> links, Map<String, BanRef> bans, boolean newAccount,
                                       AltsConfig.Mode mode, boolean enforceAllowed, Instant now) {
        List<Finding> findings = new ArrayList<>();
        for (AltLink link : links) {
            BanRef ban = bans.get(link.uuid());
            if (ban == null) continue;
            Rule rule = rule(link, now);
            if (rule == null) continue;
            Action action = switch (rule) {
                case DEVICE -> newAccount ? Action.DENY : Action.NOTIFY;
                case RECENT_IP -> newAccount ? Action.NOTIFY : Action.WATCH;
                case OLD_IP -> Action.WATCH;
            };
            findings.add(new Finding(link.uuid(), ban.banId(), rule, cap(action, mode, enforceAllowed), signals(link)));
        }
        findings.sort((a, b) -> b.action().compareTo(a.action()));
        return findings;
    }

    static @Nullable Rule rule(AltLink link, Instant now) {
        if (link.has(Kind.DEVICE) || link.has(Kind.DISCORD) || link.has(Kind.CONFIRMED)) return Rule.DEVICE;
        if (link.has(Kind.IP)) {
            return link.recentIp().isAfter(now.minus(RECENT_IP)) ? Rule.RECENT_IP : Rule.OLD_IP;
        }
        return null;
    }

    static Action cap(Action action, AltsConfig.Mode mode, boolean enforceAllowed) {
        Action ceiling = switch (mode) {
            case WATCH -> Action.WATCH;
            case NOTIFY -> Action.NOTIFY;
            case ENFORCE -> enforceAllowed ? Action.DENY : Action.NOTIFY;
        };
        return action.compareTo(ceiling) > 0 ? ceiling : action;
    }

    static List<String> signals(AltLink link) {
        List<String> signals = new ArrayList<>();
        for (Kind kind : link.kinds()) signals.add(kind.key);
        return signals;
    }

    /** The strongest action among the findings, or {@code null} for none. */
    public static @Nullable Action strongest(Collection<Finding> findings) {
        Action best = null;
        for (Finding finding : findings) {
            if (best == null || finding.action().compareTo(best) > 0) best = finding.action();
        }
        return best;
    }

    /** An active ban of a linked account. */
    public record BanRef(int banId, @Nullable Instant expiresAt) {
    }

    /** One banned account the joining one looks like, and what to do about it. */
    public record Finding(String bannedUuid, int banId, Rule rule, Action action, List<String> signals) {
        public Finding {
            signals = List.copyOf(signals);
        }
    }

    public enum Rule {
        DEVICE("device"),
        RECENT_IP("recent-ip"),
        OLD_IP("old-ip");

        public final String key;

        Rule(String key) {
            this.key = key;
        }
    }

    /** Ordered from mildest to strongest. */
    public enum Action {
        WATCH("watch"),
        NOTIFY("notify"),
        DENY("deny");

        public final String key;

        Action(String key) {
            this.key = key;
        }

        public static @Nullable Action parse(String value) {
            for (Action action : values()) {
                if (action.key.equals(value)) return action;
            }
            return null;
        }
    }
}
