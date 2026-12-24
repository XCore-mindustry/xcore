package org.xcore.plugin.event.handler;

import org.xcore.plugin.cases.CaseNoticeService;
import org.xcore.plugin.cases.RecentPlayers;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.InlineStorageExecutor;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.permission.PermissionSessions;
import org.xcore.plugin.permission.RolesWorld;
import org.xcore.plugin.permission.grant.InMemoryGrantStore;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.service.PlayerDisplayService;
import org.xcore.plugin.service.PrivateMessageService;
import org.xcore.plugin.service.map.MapVoteObserverService;
import org.xcore.plugin.service.moderation.warn.WarnNotifier;
import org.xcore.plugin.session.ObserverService;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.social.presence.PresenceService;
import org.xcore.plugin.vote.VoteService;

import static org.mockito.Mockito.mock;

/**
 * Builds a {@link ConnectionHandler} with mocks for every dependency. A test replaces only the
 * fields it cares about, so a new dependency is added here once instead of in every test.
 */
public final class ConnectionHandlerFixture {
    public SessionService sessions = mock(SessionService.class);
    public NetworkService network = mock(NetworkService.class);
    public TomlXcoreConfig config = new TomlXcoreConfig();
    public TomlSecretsConfig secrets = new TomlSecretsConfig();
    public VoteService votes = mock(VoteService.class);
    public PrivateMessageService privateMessages = mock(PrivateMessageService.class);
    public PlayerDisplayService display = mock(PlayerDisplayService.class);
    public ObserverService observers = mock(ObserverService.class);
    public MapVoteObserverService mapObservers = mock(MapVoteObserverService.class);
    /** Both legs run inline: the storage phase on the calling thread, the game-thread continuation straight after. */
    public Async async = new Async(InlineStorageExecutor.create(), Runnable::run);
    /** Roles over an empty store: nobody holds anything unless the game's admin list is trusted. */
    public PermissionSessions permissionSessions = permissionSessions(false);
    public CaseNoticeService caseNotices = mock(CaseNoticeService.class);
    public WarnNotifier warns = mock(WarnNotifier.class);
    public RecentPlayers recentPlayers = mock(RecentPlayers.class);
    public PresenceService presence = mock(PresenceService.class);

    public static PermissionSessions permissionSessions(boolean trustNativeAdmins) {
        return new RolesWorld("mini-pvp", new RolesWorld.MutableClock(), new InMemoryGrantStore(), trustNativeAdmins).sessions;
    }

    public ConnectionHandler build() {
        return new ConnectionHandler(sessions, network, config, secrets, votes, privateMessages, display, observers,
                mapObservers, async, permissionSessions, caseNotices, warns, recentPlayers, presence);
    }
}
