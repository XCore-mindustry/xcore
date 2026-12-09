package org.xcore.plugin.database.repository;

import com.mongodb.client.MongoDatabase;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.concurrent.StorageExecutor;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.database.ReactiveMongoStore;
import org.xcore.plugin.metrics.MetricsService;
import org.xcore.plugin.service.stats.PlayerTotalsStore;

import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;

/**
 * Builds a {@link GameDataRepository} with mocks for every dependency. A test replaces only the
 * fields it cares about, such as a real {@code database} or {@code storage}, so a new dependency is added here once.
 */
public final class GameDataRepositoryFixture {
    public MongoDatabase database = mock(MongoDatabase.class, RETURNS_DEEP_STUBS);
    public ReactiveMongoStore reactive = mock(ReactiveMongoStore.class, RETURNS_DEEP_STUBS);
    public TomlSecretsConfig secrets = new TomlSecretsConfig();
    /** Statistics off: matches go straight to the games collection. */
    public PlayerTotalsStore totals = mock(PlayerTotalsStore.class);
    public StorageExecutor storage = mock(StorageExecutor.class);
    public @Nullable MetricsService metrics;

    public GameDataRepository build() {
        return new GameDataRepository(database, reactive, secrets, totals, storage, metrics);
    }
}
