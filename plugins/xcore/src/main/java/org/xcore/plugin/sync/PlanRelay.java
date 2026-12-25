package org.xcore.plugin.sync;

import arc.struct.Seq;
import arc.util.Reflect;
import arc.util.Time;
import arc.util.Timekeeper;
import mindustry.Vars;
import mindustry.core.NetServer;
import mindustry.entities.units.BuildPlan;
import mindustry.gen.ClientPlanSnapshotReceivedCallPacket;
import mindustry.gen.Player;
import mindustry.io.TypeIO.ClientBuildPlans;
import mindustry.net.NetConnection;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Shows teammates what each player plans to build. Mindustry does it for everyone in one tick, with
 * one packet per pair of teammates even when nobody plans anything; here every player has their own
 * turn, and "no plans" goes once to those who saw some.
 */
final class PlanRelay {
    /** The period of {@code NetServer.planPreviewSyncTime}. */
    private static final long INTERVAL = 500;
    /** Plans per packet, as in {@code NetServer.sync}. */
    private static final int CHUNK = 900 / 12;

    /** Mindustry relays the plans itself as soon as this is not reset for {@link #INTERVAL}. */
    private final Timekeeper mindustryTimer = Reflect.get(NetServer.class, "planPreviewSyncTime");
    private final PlayerRotation rotation = new PlayerRotation();
    /** Who may see plans of a player. A player missing here may be seen by the whole team. */
    private final Map<Player, Set<Player>> viewers = new WeakHashMap<>();
    private long heldAt;

    void update(long now, List<Player> players) {
        // Mindustry had its own turn, or this is the first one: what it showed to whom is unknown.
        if (Time.timeSinceMillis(heldAt) > INTERVAL) viewers.clear();
        heldAt = Time.millis();
        mindustryTimer.reset();
        for (Player player : rotation.next(now, INTERVAL, players)) relay(player);
    }

    private void relay(Player player) {
        Seq<Player> team = player.team().data().players.select(other ->
                other != player && !other.isLocal() && other.con != null && other.con.isConnected());
        Set<Player> seenBy = viewers.get(player);
        if (seenBy == null) {
            viewers.put(player, seenBy = Collections.newSetFromMap(new WeakHashMap<>()));
            team.each(seenBy::add);
        }
        Seq<BuildPlan> plans = player.getPreviewPlans();

        if (plans.isEmpty()) {
            // Reliable, because it is not repeated: a lost packet would leave the plans on the screen.
            Seq<Player> last = team.select(seenBy::remove);
            if (last.any()) send(player, ++player.lastPreviewPlanGroupServer, null, last, true);
            return;
        }
        team.each(seenBy::add);
        int group = ++player.lastPreviewPlanGroupServer;
        for (int from = 0; from < plans.size; from += CHUNK) {
            var part = new ClientBuildPlans();
            part.addAll(plans, from, Math.min(CHUNK, plans.size - from));
            send(player, group, part, team, false);
        }
    }

    private static void send(Player player, int group, ClientBuildPlans plans, Seq<Player> to, boolean reliable) {
        var packet = new ClientPlanSnapshotReceivedCallPacket();
        packet.player = player;
        packet.groupId = group;
        packet.plans = plans;
        Vars.net.send(packet, to.<NetConnection>map(other -> other.con), reliable);
    }
}
