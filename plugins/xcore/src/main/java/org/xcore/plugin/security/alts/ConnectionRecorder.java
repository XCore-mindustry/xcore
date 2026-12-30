package org.xcore.plugin.security.alts;

import arc.util.Log;
import com.ospx.flubundle.Bundle;
import io.avaje.inject.PostConstruct;
import io.avaje.inject.PreDestroy;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.game.EventType;
import mindustry.gen.Groups;
import mindustry.gen.Player;
import mindustry.net.NetConnection;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.ScheduledTasks;
import org.xcore.plugin.config.AltsConfig;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.database.repository.BanDataRepository;
import org.xcore.plugin.event.EventSubscriptions;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.model.BanData;
import org.xcore.plugin.permission.PermissionNodes;
import org.xcore.plugin.permission.PermissionService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.startup.ShutdownOrder;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import static arc.util.Strings.stripColors;
import static com.ospx.flubundle.Bundle.args;

/**
 * Writes every join into the ledger and acts on what it shows. The player is already in: the game
 * thread takes a snapshot, the storage executor does the reads, and the game thread then tells
 * staff and, in {@code enforce} mode, kicks a new account of a banned player.
 */
@Singleton
@RequiredArgsConstructor
public class ConnectionRecorder {
    /** How often the ledger drops what it no longer needs to keep. */
    static final float SWEEP_SECONDS = 6 * 60 * 60;

    private final AltsSettings settings;
    private final EvasionEvaluator evaluator;
    private final ConnectionRepository connections;
    private final AltsStore store;
    private final BanDataRepository bans;
    private final SessionService sessions;
    private final PermissionService permissions;
    private final Bundle bundle;
    private final TomlSecretsConfig secrets;
    private final Async async;
    private final OnlineLinks onlineLinks;
    private final EventSubscriptions subscriptions = new EventSubscriptions();
    private final ScheduledTasks tasks = new ScheduledTasks(ConnectionRecorder.class);

    @PostConstruct
    public void start() {
        subscriptions.on(EventType.PlayerJoin.class, e -> onJoin(e.player));
        subscriptions.on(EventType.PlayerLeave.class, e -> onlineLinks.forget(e.player.uuid()));
        tasks.every(60f, SWEEP_SECONDS, () -> async.run(this::sweep));
    }

    @PreDestroy(priority = ShutdownOrder.STOP_PRODUCERS)
    public void stop() {
        subscriptions.close();
        tasks.close();
    }

    void onJoin(Player player) {
        if (!settings.enabled() || player.con == null) return;
        Sighting sighting = snapshot(player, settings.server(), Instant.now());
        NetConnection con = player.con;
        onlineLinks.checkStarted(sighting.uuid(), sighting.at());
        async.supply(() -> evaluator.onJoin(sighting)).thenMain((outcome, error) -> {
            if (error != null) {
                onlineLinks.checkFailed(sighting.uuid());
                Log.warn("Alts: the join of @ was not checked: @", sighting.uuid(), error.toString());
                return;
            }
            act(sighting, con, outcome);
        });
    }

    /** The plain values of a join; game thread only. */
    static Sighting snapshot(Player player, String server, Instant at) {
        String ip = player.con.address;
        Set<String> copresent = new HashSet<>();
        Groups.player.each(other -> {
            if (other != player && other.con != null && ip != null && ip.equals(other.con.address)
                    && !other.uuid().equals(player.uuid())) {
                copresent.add(other.uuid());
            }
        });
        return new Sighting(player.uuid(), player.con.usid, ip, stripColors(player.name), server, at,
                Sighting.Via.JOIN, copresent);
    }

    /** Announces the notices and kicks for {@code denyBy}, but only the connection that was checked. */
    void act(Sighting sighting, NetConnection checked, EvasionEvaluator.Outcome outcome) {
        // A player who left meanwhile has no entry to clear later.
        if (playerOn(checked, sighting.uuid()) != null) onlineLinks.remember(sighting.uuid(), outcome.links());
        for (EvasionEvaluator.Notice notice : outcome.notices()) {
            Log.info("Alts: @ (@) looks like the account under ban B-@ (@, @): @", notice.name(), notice.uuid(),
                    notice.banId(), notice.rule().key, String.join("+", notice.signals()), notice.action().key);
            sessions.broadcastFiltered("alts-flag", args(
                    "name", notice.name(),
                    "pid", notice.pid() == null ? "-" : notice.pid(),
                    // Text, or the bundle groups the digits and the command cannot be typed as shown.
                    "lookup", notice.pid() == null ? "-" : notice.pid().toString(),
                    "bannedName", stripColors(notice.bannedName() == null ? "" : notice.bannedName()),
                    "bannedPid", notice.bannedPid() == null ? "-" : notice.bannedPid(),
                    "banId", notice.banId(),
                    "signals", String.join(", ", notice.signals()),
                    "action", notice.action().key
            ), session -> permissions.has(session, PermissionNodes.MODERATION_ALTS));
        }
        announceNewDevice(sighting, outcome.newDevice());
        BanData root = outcome.denyBy();
        // The decision was made on another thread: the ban may have run out, or enforcement
        // been switched off, since.
        if (root == null || root.expired() || !settings.enforcing()) return;
        // A rejoin is checked on its own: only the connection this join came on is kicked.
        Player player = playerOn(checked, sighting.uuid());
        if (player == null || !checked.isConnected()) return;
        Session session = sessions.get(player);
        Localization local = session != null ? session.locale() : new Localization(bundle);
        player.con.kick(local.format("tempban-content",
                BanNotice.of(root, sighting.name(), null, secrets.externalLinks.discordUrl, Instant.now())), 0);
    }

    /** The online player on that connection, if it is still the account that was checked. */
    private static @Nullable Player playerOn(NetConnection checked, String uuid) {
        Player player = Groups.player.find(p -> p.con == checked);
        return player != null && player.uuid().equals(uuid) ? player : null;
    }

    /** A known account on a device and address that are not its own: perhaps not its owner. Watch mode only logs it. */
    private void announceNewDevice(Sighting sighting, EvasionEvaluator.@Nullable NewDevice found) {
        if (found == null) return;
        Log.info("Alts: @ (@) joined from a device and address the account is not known by", found.name(), sighting.uuid());
        if (settings.config().mode() == AltsConfig.Mode.WATCH) return;
        sessions.broadcastFiltered("alts-new-device", args(
                "name", found.name(),
                "pid", found.pid() == null ? "-" : found.pid()
        ), session -> permissions.has(session, PermissionNodes.MODERATION_ALTS));
    }

    /** Drops records not seen within the retention, except those of banned and flagged accounts. */
    void sweep() {
        if (!settings.enabled()) return;
        try {
            Set<String> held = new HashSet<>(bans.activeUuids());
            held.addAll(store.flaggedAccounts());
            long removed = connections.sweep(Duration.ofDays(settings.config().retentionDays), held, Instant.now());
            if (removed > 0) Log.info("Alts: dropped @ connection records past retention", removed);
        } catch (RuntimeException error) {
            Log.warn("Alts: the retention sweep failed: @", error.toString());
        }
    }
}
