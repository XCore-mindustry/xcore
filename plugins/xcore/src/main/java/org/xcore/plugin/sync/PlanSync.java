package org.xcore.plugin.sync;

import arc.struct.Seq;
import arc.util.Reflect;
import arc.util.Timekeeper;
import mindustry.core.NetServer;
import mindustry.entities.units.BuildPlan;
import mindustry.gen.Call;
import mindustry.gen.Player;
import mindustry.io.TypeIO.ClientBuildPlans;

import java.util.List;

/**
 * Shows teammates what each player plans to build, a few players at a time. {@code NetServer.sync}
 * does it for everyone in one tick, with a packet for every pair of teammates.
 */
final class PlanSync {
    /** The period of {@code NetServer.planPreviewSyncTime}. */
    static final long INTERVAL = 500;
    /** Plans per packet, as in {@code NetServer.sync}. */
    private static final int CHUNK = 900 / 12;

    /** Mindustry sends the plans itself as soon as this is not reset for {@link #INTERVAL}. */
    private final Timekeeper mindustryTimer = Reflect.get(NetServer.class, "planPreviewSyncTime");
    private final PlayerRotation rotation = new PlayerRotation();

    void update(long now, List<Player> players) {
        mindustryTimer.reset();
        rotation.next(now, INTERVAL, players).forEach(PlanSync::send);
    }

    private static void send(Player player) {
        int group = ++player.lastPreviewPlanGroupServer;
        Seq<BuildPlan> plans = player.getPreviewPlans();
        if (plans.isEmpty()) sendToTeam(player, group, null);
        for (int from = 0; from < plans.size; from += CHUNK) {
            var part = new ClientBuildPlans();
            part.addAll(plans, from, Math.min(CHUNK, plans.size - from));
            sendToTeam(player, group, part);
        }
    }

    private static void sendToTeam(Player player, int group, ClientBuildPlans plans) {
        for (Player other : player.team().data().players) {
            if (other != player && !other.isLocal() && other.con != null && other.con.isConnected()) {
                Call.clientPlanSnapshotReceived(other.con, player, group, plans);
            }
        }
    }
}
