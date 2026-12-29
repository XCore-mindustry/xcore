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

import java.time.Duration;
import java.time.Instant;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** {@code player_connections} against a real MongoDB: trimming, crowd counts and household reads. */
@Testcontainers(disabledWithoutDocker = true)
class ConnectionRepositoryIntegrationTest {
    @Container
    private static final GenericContainer<?> MONGO = new GenericContainer<>("mongo:7.0").withExposedPorts(27017);
    private static final Instant NOW = Instant.parse("2026-12-01T00:00:00Z");

    private static MongoClient client;
    private ConnectionRepository connections;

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
        MongoDatabase database = client.getDatabase("connections_test");
        database.drop();
        connections = new ConnectionRepository(database, new TomlSecretsConfig());
    }

    private void seen(String uuid, String server, String device, String ip, Instant at, Set<String> copresent) {
        connections.record(new Sighting(uuid, device, ip, uuid, server, at, Sighting.Via.JOIN, copresent),
                new IdentityKeys.Keys(device, ip, "net-" + ip));
    }

    @Test
    void anAccountKeepsItsNewestRecords() {
        for (int i = 0; i <= ConnectionRepository.MAX_PER_ACCOUNT; i++) {
            seen("me", "a", "d" + i, "ip", NOW.plusSeconds(i), Set.of());
        }
        var records = connections.ofAccount("me");
        assertThat(records).hasSize(ConnectionRepository.MAX_PER_ACCOUNT);
        assertThat(records).noneMatch(record -> "d0".equals(record.device()));
    }

    @Test
    void onlyTheFirstRecordIsTheOriginEvenAfterItIsDropped() {
        seen("me", "a", "phone", "home", NOW.minus(Duration.ofDays(100)), Set.of());
        seen("me", "a", "stranger", "elsewhere", NOW, Set.of());
        assertThat(connections.ofAccount("me")).filteredOn(ConnectionRecord::origin)
                .singleElement().extracting(ConnectionRecord::device).isEqualTo("phone");

        connections.sweep(Duration.ofDays(90), Set.of(), NOW);
        seen("me", "a", "stranger", "elsewhere", NOW, Set.of());
        assertThat(connections.ofAccount("me")).singleElement().matches(record -> !record.origin());
    }

    @Test
    void aPlaceHasOneNotice() {
        var keys = new IdentityKeys.Keys("d", "ip", "net");
        var sighting = new Sighting("me", "d", "ip", "me", "a", NOW, Sighting.Via.BAN_DENIED, Set.of());
        connections.record(sighting, keys);
        assertThat(connections.takeNotice(sighting, keys)).isTrue();
        connections.record(sighting, keys);
        assertThat(connections.takeNotice(sighting, keys)).isFalse();
    }

    @Test
    void crowdCountsDistinctAccountsSinceTheWindow() {
        seen("me", "a", "d1", "ip", NOW, Set.of());
        seen("b", "a", "d2", "ip", NOW, Set.of());
        seen("b", "b", "d3", "ip", NOW, Set.of());
        seen("old", "a", "d4", "ip", NOW.minus(Duration.ofDays(40)), Set.of());

        var crowd = connections.crowd(connections.ofAccount("me"), NOW.minus(AltLinks.CROWD_WINDOW));
        assertThat(crowd).containsEntry("ip", 2).containsEntry("net-ip", 2);
    }

    @Test
    void householdRecordsAreReadOnTheirOwn() {
        seen("me", "a", "d1", "ip", NOW, Set.of());
        seen("sister", "a", "d2", "ip", NOW.minusSeconds(60), Set.of("me"));
        seen("stranger", "a", "d3", "ip", NOW, Set.of());

        assertThat(connections.copresentWith("me", connections.ofAccount("me")))
                .extracting(ConnectionRecord::uuid).containsExactly("sister");
    }
}
