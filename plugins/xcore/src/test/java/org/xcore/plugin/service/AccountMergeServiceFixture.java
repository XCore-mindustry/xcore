package org.xcore.plugin.service;

import com.mongodb.MongoClientException;
import com.mongodb.client.MongoClient;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.BanDataRepository;
import org.xcore.plugin.database.repository.GameDataRepository;
import org.xcore.plugin.database.repository.MuteDataRepository;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.database.repository.WarnDataRepository;
import org.xcore.plugin.permission.grant.GrantStore;
import org.xcore.plugin.permission.grant.InMemoryGrantStore;
import org.xcore.plugin.rating.ladder.LadderService;
import org.xcore.plugin.service.moderation.AuditService;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.social.friends.FriendStore;
import org.xcore.plugin.social.friends.InMemoryFriendStore;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Builds an {@link AccountMergeService} with mocks for every dependency. A test replaces only
 * the fields it cares about. The default Mongo client is a standalone server without sessions,
 * so a merge takes the non-transactional path and repositories see a {@code null} session.
 */
public final class AccountMergeServiceFixture {
    public MongoClient mongo = standaloneMongo();
    public PlayerDataRepository players = mock(PlayerDataRepository.class);
    public GameDataRepository games = mock(GameDataRepository.class);
    public BanDataRepository bans = mock(BanDataRepository.class);
    public MuteDataRepository mutes = mock(MuteDataRepository.class);
    public WarnDataRepository warns = mock(WarnDataRepository.class);
    public GrantStore grants = new InMemoryGrantStore();
    public FriendStore friends = new InMemoryFriendStore();
    public AuditService audit = mock(AuditService.class);
    public SessionService sessions = mock(SessionService.class);
    public PlayerDisplayService display = mock(PlayerDisplayService.class);
    public NetworkService network = mock(NetworkService.class);
    public FindService find = mock(FindService.class);
    public TopMenuCacheService topMenuCache = mock(TopMenuCacheService.class);
    public LadderService ladder = mock(LadderService.class);
    public TomlXcoreConfig config = new TomlXcoreConfig();

    public AccountMergeService build() {
        var transaction = new AccountMergeTransaction(mongo, players, games, bans, mutes, warns, grants, friends, audit, ladder, config);
        var refresh = new AccountMergeRefresh(sessions, display, network, topMenuCache, ladder, config);
        return new AccountMergeService(players, find, transaction, refresh);
    }

    /** A client whose server refuses sessions, as a standalone MongoDB does. */
    public static MongoClient standaloneMongo() {
        MongoClient client = mock(MongoClient.class);
        when(client.startSession()).thenThrow(new MongoClientException("Sessions are not supported by this server"));
        return client;
    }
}
