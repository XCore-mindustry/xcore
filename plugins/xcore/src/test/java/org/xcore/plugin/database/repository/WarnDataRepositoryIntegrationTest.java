package org.xcore.plugin.database.repository;

import com.mongodb.MongoException;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import org.bson.Document;
import org.bson.codecs.pojo.PojoCodecProvider;
import org.bson.conversions.Bson;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.xcore.plugin.model.WarnData;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static com.mongodb.MongoClientSettings.getDefaultCodecRegistry;
import static org.assertj.core.api.Assertions.assertThat;
import static org.bson.codecs.configuration.CodecRegistries.fromProviders;
import static org.bson.codecs.configuration.CodecRegistries.fromRegistries;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@Testcontainers(disabledWithoutDocker = true)
class WarnDataRepositoryIntegrationTest {
    @Container
    private static final GenericContainer<?> MONGO = new GenericContainer<>("mongo:7.0").withExposedPorts(27017);

    private static MongoClient client;
    private MongoDatabase database;
    private WarnDataRepository warns;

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
        database = client.getDatabase("warns").withCodecRegistry(fromRegistries(getDefaultCodecRegistry(),
                fromProviders(PojoCodecProvider.builder().automatic(true).build())));
        database.drop();
        var fixture = new WarnDataRepositoryFixture();
        fixture.database = database;
        warns = fixture.build();
    }

    @Test
    void warnsAreNumberedAndListedOldestFirst() {
        warns.insertOnce(warn("player", null));
        warns.insertOnce(warn("other", null));
        warns.insertOnce(warn("player", null));

        assertThat(warns.activeOf("player")).extracting(warn -> warn.warnId).containsExactly(1, 3);
        assertThat(warns.findActive(2).uuid).isEqualTo("other");
    }

    @Test
    void aRepeatedRequestReturnsTheFirstWarn() {
        var first = warns.insertOnce(warn("player", "request-1"));
        var repeated = warns.insertOnce(warn("player", "request-1"));

        assertThat(repeated.warnId).isEqualTo(first.warnId);
        assertThat(warns.activeOf("player")).hasSize(1);
    }

    @Test
    void serversCarryingOutOneRequestTogetherStoreOneWarn() throws Exception {
        int servers = 8;
        var start = new CountDownLatch(1);
        try (var workers = Executors.newFixedThreadPool(servers)) {
            var results = IntStream.range(0, servers).mapToObj(_ -> workers.submit((Callable<Integer>) () -> {
                start.await();
                return warns.insertOnce(warn("player", "request-1")).warnId;
            })).toList();
            start.countDown();

            int stored = results.getFirst().get(10, TimeUnit.SECONDS);
            for (var result : results) assertThat(result.get(10, TimeUnit.SECONDS)).isEqualTo(stored);
        }
        assertThat(warns.activeOf("player")).hasSize(1);
    }

    @Test
    void anExpiredWarnDoesNotCountBeforeMongoDeletesIt() {
        // Only the clock is asked: the TTL monitor runs once a minute.
        var expired = warn("player", null);
        expired.expireDate = Instant.now().minusSeconds(1);
        warns.insertOnce(expired);

        assertThat(warns.activeOf("player")).isEmpty();
        assertThat(warns.findActive(expired.warnId)).isNull();
        assertThat(warns.deleteActive(expired.warnId)).isNull();
        assertThat(warns.claimUnseen("player")).isEmpty();
    }

    @Test
    void aWarnIsTakenBackOnce() {
        int warnId = warns.insertOnce(warn("player", null)).warnId;

        assertThat(warns.deleteActive(warnId).uuid).isEqualTo("player");
        assertThat(warns.deleteActive(warnId)).isNull();
        assertThat(warns.activeOf("player")).isEmpty();
    }

    @Test
    void anUnseenWarnIsClaimedOnceUnlessItIsGivenBack() {
        warns.insertOnce(warn("player", null));

        var claimed = warns.claimUnseen("player");
        assertThat(claimed).hasSize(1);
        assertThat(warns.claimUnseen("player")).isEmpty();

        warns.markUnseen(claimed);
        assertThat(warns.claimUnseen("player")).hasSize(1);
    }

    @Test
    @SuppressWarnings("unchecked")
    void warnsMarkedBeforeTheStoreFailedAreStillShown() {
        warns.insertOnce(warn("player", null));
        warns.insertOnce(warn("player", null));
        MongoCollection<WarnData> failing = mock(MongoCollection.class, delegatesTo(database.getCollection("warns", WarnData.class)));
        doCallRealUpdateThenFail(failing);
        var fixture = new WarnDataRepositoryFixture();
        when(fixture.database.getCollection("warns", WarnData.class)).thenReturn(failing);

        assertThat(fixture.build().claimUnseen("player")).extracting(warn -> warn.warnId).containsExactly(1);
        assertThat(warns.claimUnseen("player")).extracting(warn -> warn.warnId).containsExactly(2);
    }

    /** The first update goes through; the next finds the store gone. */
    private void doCallRealUpdateThenFail(MongoCollection<WarnData> failing) {
        var real = database.getCollection("warns", WarnData.class);
        doAnswer(call -> real.updateOne(call.<Bson>getArgument(0), call.<Bson>getArgument(1)))
                .doThrow(new MongoException("failover"))
                .when(failing).updateOne(any(Bson.class), any(Bson.class));
    }

    @Test
    void expiredWarnsAreLeftToTheTtlIndex() {
        var ttl = database.getCollection("warns").listIndexes().into(new ArrayList<>()).stream()
                .filter(index -> index.get("key", Document.class).containsKey("expire_date")).toList();

        assertThat(ttl).singleElement().satisfies(index ->
                assertThat(index.get("expireAfterSeconds", Number.class).longValue()).isZero());
    }

    @Test
    void readOnlyModeChangesNothing() {
        warns.insertOnce(warn("player", null));
        var fixture = new WarnDataRepositoryFixture();
        fixture.database = database;
        fixture.secrets.database.readOnly = true;
        var readOnly = fixture.build();

        assertThat(readOnly.deleteActive(1)).isNull();
        assertThat(readOnly.claimUnseen("player")).isEqualTo(List.of());
        assertThat(warns.claimUnseen("player")).hasSize(1);
    }

    private static WarnData warn(String uuid, String requestId) {
        return WarnData.builder().uuid(uuid).name("Player").adminName("Mod").adminDiscordId("").reason("spam")
                .requestId(requestId).expireDate(Instant.now().plus(Duration.ofDays(30))).build();
    }
}
