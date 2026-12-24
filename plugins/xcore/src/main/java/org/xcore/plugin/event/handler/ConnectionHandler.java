package org.xcore.plugin.event.handler;

import arc.util.Log;
import jakarta.inject.Singleton;
import mindustry.game.EventType.PlayerJoin;
import mindustry.game.EventType.PlayerLeave;
import mindustry.gen.Player;
import org.xcore.plugin.cases.CaseNoticeService;
import org.xcore.plugin.cases.RecentPlayers;
import org.xcore.plugin.cases.ReportService;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.permission.PermissionSessions;
import org.xcore.plugin.permission.role.PermissionSet;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.service.PlayerDisplayService;
import org.xcore.plugin.service.PrivateMessageService;
import org.xcore.plugin.service.map.MapVoteObserverService;
import org.xcore.plugin.service.moderation.warn.WarnNotifier;
import org.xcore.plugin.session.ObserverService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.social.presence.PresenceService;
import org.xcore.plugin.vote.VoteService;

import java.util.Objects;

@Singleton
public class ConnectionHandler {

    private final SessionService sessionService;
    private final TomlXcoreConfig config;
    private final VoteService voteService;
    private final PlayerDisplayService playerDisplayService;
    private final ObserverService observerService;
    private final MapVoteObserverService mapVoteObserverService;
    private final Async async;
    private final PermissionSessions permissionSessions;
    private final RecentPlayers recentPlayers;
    private final PresenceService presence;

    private final ConnectionAnnouncements announcements;
    private final JoinNotifications notifications;

    public ConnectionHandler(SessionService sessionService,
                             NetworkService network,
                             TomlXcoreConfig config,
                             TomlSecretsConfig secretsConfig,
                             VoteService voteService,
                             PrivateMessageService privateMessageService,
                             PlayerDisplayService playerDisplayService,
                             ObserverService observerService,
                             MapVoteObserverService mapVoteObserverService,
                             Async async,
                             PermissionSessions permissionSessions,
                             CaseNoticeService caseNotices,
                             WarnNotifier warns,
                             RecentPlayers recentPlayers,
                             PresenceService presence) {
        this.sessionService = sessionService;
        this.config = config;
        this.voteService = voteService;
        this.playerDisplayService = playerDisplayService;
        this.observerService = observerService;
        this.mapVoteObserverService = mapVoteObserverService;
        this.async = async;
        this.permissionSessions = permissionSessions;
        this.recentPlayers = recentPlayers;
        this.presence = presence;
        announcements = new ConnectionAnnouncements(sessionService, network, config);
        notifications = new JoinNotifications(privateMessageService, caseNotices, warns, secretsConfig);
    }

    public void onPlayerJoin(PlayerJoin event) {
        if (event == null || event.player == null) return;
        var player = event.player;

        var join = new JoinSnapshot(
                player.uuid(),
                player.ip(),
                player.coloredName(),
                player.admin,
                player.con != null && player.getInfo() != null && player.getInfo().timesJoined < 5,
                player
        );

        if (join.admin()) {
            player.admin(false);
        }

        async.forPlayer(
                player,
                () -> prepareJoin(join),
                (p, prepared) -> completeJoin(p, join, prepared),
                (p, error) -> p.kick("Failed to load player data. Please reconnect.")
        );
    }

    private PreparedJoin prepareJoin(JoinSnapshot join) {
        PlayerData data = sessionService.loadPlayerData(join.uuid());

        String currentIp = join.ip();
        String currentName = join.name();
        boolean ipChanged = !Objects.equals(data.ip, currentIp);
        boolean nameChanged = !Objects.equals(data.nickname, currentName);

        data.nickname = currentName;
        data.player = join.player();

        boolean connectionDataChanged = data.exists && (ipChanged || nameChanged);
        if (connectionDataChanged) {
            sessionService.updateConnectionData(data, currentIp, currentName);
        }

        if (!data.exists) {
            data.ip = currentIp;
            data.exists = true;
            sessionService.persistData(data);
        }

        var notificationsForJoin = notifications.prepare(data.uuid);

        // The game's admin list vouches for a connection only from the address it knows.
        boolean nativeAdmin = permissionSessions.trustsNativeAdmin(join.admin()) && !ipChanged;
        PermissionSet permissions = permissionSessions.load(data.uuid, nativeAdmin);
        return new PreparedJoin(data, ipChanged, permissions, nativeAdmin, notificationsForJoin);
    }

    private void completeJoin(Player player, JoinSnapshot join, PreparedJoin prepared) {
        // The admin flag is computed from the grants once the session exists; the game's own
        // list gives nothing by itself and is never written.
        boolean revokeAdmin = join.admin() && permissionSessions.trustsNativeAdmin(true) && prepared.ipChanged();

        Session session = sessionService.registerLogin(player, prepared.data());
        if (session == null || session.data == null) {
            Log.err("Session is null! Player: @", player);
            player.kick("Session is null! Write to us on Discord to resolve issues.");
            return;
        }

        permissionSessions.attach(session, prepared.permissions(), prepared.nativeAdmin());

        recentPlayers.joined(session.data.uuid);
        observerService.restore(player);

        PlayerData data = session.data;
        var locale = session.locale();
        notifications.welcome(player, locale, revokeAdmin);

        playerDisplayService.refresh(session);
        presence.joined(session);

        notifications.deliver(player, session, locale, join.firstJoin(), prepared.notifications());
        announcements.publish(player, data, true);
    }

    private record JoinSnapshot(
            String uuid,
            String ip,
            String name,
            boolean admin,
            boolean firstJoin,
            Player player
    ) {
    }

    private record PreparedJoin(PlayerData data, boolean ipChanged,
                                PermissionSet permissions, boolean nativeAdmin, JoinNotifications.Pending notifications) {
    }

    public void onPlayerLeave(PlayerLeave event) {
        if (event == null || event.player == null) return;
        Player player = event.player;

        mapVoteObserverService.unregisterViewing(player.uuid());
        Session leaving = sessionService.get(player);
        recentPlayers.left(leaving, ReportService.isStaff(leaving));
        Session session = sessionService.registerLogout(player);
        PlayerData data = session != null ? session.data : null;

        voteService.handleLeave(player);

        if (data != null) {
            presence.left(data);
            announcements.publish(player, data, false);
        }
    }
}
