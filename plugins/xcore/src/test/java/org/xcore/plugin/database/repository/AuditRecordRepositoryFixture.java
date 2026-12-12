package org.xcore.plugin.database.repository;

import com.mongodb.client.MongoDatabase;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.database.ReactiveMongoStore;

import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;

/**
 * Builds a {@link AuditRecordRepository} with mocks for every dependency. A test replaces only the
 * fields it cares about, such as a real {@code database}, so a new dependency is added here once.
 */
public final class AuditRecordRepositoryFixture {
    public MongoDatabase database = mock(MongoDatabase.class, RETURNS_DEEP_STUBS);
    public ReactiveMongoStore reactive = mock(ReactiveMongoStore.class, RETURNS_DEEP_STUBS);
    public TomlSecretsConfig secrets = new TomlSecretsConfig();

    public AuditRecordRepository build() {
        return new AuditRecordRepository(database, reactive, secrets);
    }
}
