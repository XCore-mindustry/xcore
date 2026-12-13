package org.xcore.plugin.database.migration;

import com.mongodb.client.MongoDatabase;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.service.network.RedisConnectionManager;

import java.util.List;

import static org.mockito.Mockito.mock;

/**
 * Builds a {@link MigrationService} with mocks for every dependency. A test replaces only the
 * fields it cares about, so a new dependency is added here once instead of in every test.
 */
public final class MigrationServiceFixture {
    public MongoDatabase database = mock(MongoDatabase.class);
    public TomlSecretsConfig secrets = new TomlSecretsConfig();
    public TomlXcoreConfig config = new TomlXcoreConfig();
    /** Not connected: migrations take the MongoDB lock. */
    public RedisConnectionManager redis = mock(RedisConnectionManager.class);
    public List<Migration> migrations = List.of();

    public MigrationService build() {
        return new MigrationService(database, secrets, config, redis, migrations);
    }
}
