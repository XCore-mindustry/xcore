package org.xcore.plugin.vote;

import arc.util.Log;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.gen.Groups;
import mindustry.gen.Player;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.PlayerPids;
import org.xcore.plugin.permission.PermissionNodes;
import org.xcore.plugin.permission.PermissionService;
import org.xcore.plugin.security.alts.OnlineLinks;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;

import java.time.Instant;

import static com.ospx.flubundle.Bundle.args;

/** Gives the linked accounts of one person a single vote in a votekick. Game thread only. */
@Singleton
@RequiredArgsConstructor
public class LinkedVoters {
    private final OnlineLinks links;
    private final SessionService sessions;
    private final PermissionService permissions;

    /**
     * Whether {@code player} may not vote to kick anyone, being linked to a banned account or not
     * checked yet; tells them so.
     */
    public boolean refusesKicker(Player player) {
        if (unchecked(player)) return true;
        if (!links.linkedToBanned(player)) return false;
        tell(player, "error-votekick-not-allowed");
        return true;
    }

    /** Whether the vote does not count; tells the voter why, and staff when a linked account has voted. */
    boolean refuses(VoteKick kick, Player voter, int sign) {
        if (sign > 0 ? refusesKicker(voter) : unchecked(voter)) return true;
        Player earlier = Groups.player.find(other -> other != voter && kick.voted.containsKey(other.id)
                && links.linked(voter, other));
        if (earlier == null) return false;
        tell(voter, "error-vote-linked");
        if (kick.reported.add(voter.uuid())) report(kick, voter, earlier);
        return true;
    }

    /** A vote cast before the join check ended could slip past the links it is about to find. */
    private boolean unchecked(Player player) {
        if (!links.checking(player, Instant.now())) return false;
        tell(player, "error-votekick-checking");
        return true;
    }

    private void report(VoteKick kick, Player voter, Player earlier) {
        Log.info("Votekick of @: the vote of @ (@) was not counted, linked to @ (@), who voted before",
                kick.target.plainName(), voter.plainName(), voter.uuid(), earlier.plainName(), earlier.uuid());
        Object pid = pid(voter);
        sessions.broadcastFiltered("alts-votekick", args(
                "name", voter.plainName(),
                "pid", pid,
                // Text, or the bundle groups the digits and the command cannot be typed as shown.
                "lookup", String.valueOf(pid),
                "earlierName", earlier.plainName(),
                "earlierPid", pid(earlier),
                "target", kick.target.plainName()
        ), session -> permissions.has(session, PermissionNodes.MODERATION_ALTS));
    }

    private void tell(Player player, String key) {
        Session session = sessions.get(player);
        if (session != null) session.locale().send(key, args());
    }

    private Object pid(Player player) {
        Session session = sessions.get(player);
        PlayerData data = session == null ? null : session.data;
        Integer pid = data == null ? null : PlayerPids.orNull(data.pid);
        return pid == null ? "-" : pid;
    }
}
