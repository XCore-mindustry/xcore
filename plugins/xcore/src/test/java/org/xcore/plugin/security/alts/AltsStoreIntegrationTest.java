package org.xcore.plugin.security.alts;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.security.alts.EvasionPolicy.Action;
import org.xcore.plugin.security.alts.EvasionPolicy.Finding;
import org.xcore.plugin.security.alts.EvasionPolicy.Rule;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The flag writes against a real MongoDB: the pipeline update and the dismissal checks. */
@Testcontainers(disabledWithoutDocker = true)
class AltsStoreIntegrationTest {
    @Container
    private static final GenericContainer<?> MONGO = new GenericContainer<>("mongo:7.0").withExposedPorts(27017);
    private static final Instant NOW = Instant.parse("2026-12-01T00:00:00Z");

    private static MongoClient client;
    private MongoDatabase database;
    private AltsStore store;

    @BeforeAll
    static void connect() {
        client = MongoClients.create("mongodb://" + MONGO.getHost() + ":" + MONGO.getMappedPort(27017));
    }

    @AfterAll
    static void disconnect() {
        if (client != null) client.close();
    }

    @BeforeEach
    void setUp() {
        database = client.getDatabase("alts_store_test");
        database.drop();
        store = new AltsStore(database, new TomlSecretsConfig());
    }

    static Finding finding(Action action) {
        return new Finding("banned", 7, Rule.DEVICE, action, List.of("device"));
    }

    @Test
    void aNewFlagIsNewsAndTheSameOneIsNot() {
        assertThat(store.saveFlag("alt", finding(Action.NOTIFY), "a", NOW)).isTrue();
        assertThat(store.saveFlag("alt", finding(Action.NOTIFY), "b", NOW.plusSeconds(5))).isFalse();

        var flag = database.getCollection(AltsStore.FLAGS).find().first();
        assertThat(flag.getString("action")).isEqualTo("notify");
        assertThat(flag.get("hits", Number.class).intValue()).isEqualTo(2);
        assertThat(flag.getDate("first_at").toInstant()).isEqualTo(NOW);
        assertThat(flag.getString("server")).isEqualTo("b");
    }

    @Test
    void theActionOnlyGoesUp() {
        store.saveFlag("alt", finding(Action.WATCH), "a", NOW);
        assertThat(store.saveFlag("alt", finding(Action.DENY), "a", NOW)).isTrue();
        assertThat(store.saveFlag("alt", finding(Action.NOTIFY), "a", NOW)).isFalse();

        assertThat(store.denyFlagsOf("alt")).singleElement().satisfies(flag -> {
            assertThat(flag.banId()).isEqualTo(7);
            assertThat(flag.action()).isEqualTo(Action.DENY);
        });
    }

    @Test
    void aDismissedPairIsNotFlagged() {
        store.mark("alt", "banned", AltMark.Kind.DISMISSED, "staff", "siblings", NOW);

        assertThat(store.saveFlag("alt", finding(Action.DENY), "a", NOW)).isFalse();
        assertThat(database.getCollection(AltsStore.FLAGS).countDocuments()).isZero();
    }

    @Test
    void dismissingDropsTheFlagAndADismissalAloneReleasesTheAccount() {
        store.saveFlag("alt", finding(Action.DENY), "a", NOW);
        assertThat(store.denyFlagsOf("alt", Duration.ofSeconds(5))).hasSize(1);

        store.mark("alt", "banned", AltMark.Kind.DISMISSED, "staff", "siblings", NOW);
        assertThat(database.getCollection(AltsStore.FLAGS).countDocuments()).isZero();

        // A flag written by a join that raced the dismissal still does not hold the account.
        database.getCollection(AltsStore.FLAGS).insertOne(new org.bson.Document("_id", "alt|7")
                .append("uuid", "alt").append("ban_id", 7).append("banned_uuid", "banned").append("action", "deny"));
        assertThat(store.denyFlagsOf("alt", Duration.ofSeconds(5))).isEmpty();
    }
}
