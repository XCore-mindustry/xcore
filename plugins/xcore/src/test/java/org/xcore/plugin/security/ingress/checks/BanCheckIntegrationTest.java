package org.xcore.plugin.security.ingress.checks;

import arc.files.Fi;
import arc.util.Strings;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;
import com.ospx.flubundle.Bundle;
import mindustry.Vars;
import mindustry.core.NetServer;
import mindustry.net.Administration;
import org.bson.Document;
import org.bson.codecs.pojo.PojoCodecProvider;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.RealStorageExecutor;
import org.xcore.plugin.concurrent.StorageExecutor;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.database.repository.BanDataRepository;
import org.xcore.plugin.database.repository.BanDataRepositoryFixture;
import org.xcore.plugin.model.BanData;
import org.xcore.plugin.security.ingress.AccessResult;

import java.time.Instant;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;

import static com.mongodb.MongoClientSettings.getDefaultCodecRegistry;
import static org.bson.codecs.configuration.CodecRegistries.fromProviders;
import static org.bson.codecs.configuration.CodecRegistries.fromRegistries;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@Testcontainers(disabledWithoutDocker = true)
class BanCheckIntegrationTest {
    @Container
    private static final GenericContainer<?> MONGO = new GenericContainer<>("mongo:7.0")
            .withExposedPorts(27017);

    private static MongoClient client;
    private MongoDatabase database;
    private BanDataRepository repository;
    private TomlSecretsConfig config;
    private BanCheck check;
    private IngressChecksTestSupport.VarsState varsState;
    private StorageExecutor storage;
    private Administration admins;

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
        varsState = IngressChecksTestSupport.captureVarsState();
        admins = mock(Administration.class);
        var server = mock(NetServer.class);
        server.admins = admins;
        Vars.netServer = server;
        database = client.getDatabase("ban_check_identity_test").withCodecRegistry(fromRegistries(
                getDefaultCodecRegistry(), fromProviders(PojoCodecProvider.builder().automatic(true).build())));
        database.drop();
        config = new TomlSecretsConfig();
        config.externalLinks.discordUrl = "https://discord.example";
        var fixture = new BanDataRepositoryFixture();
        fixture.database = database;
        fixture.secrets = config;
        repository = spy(fixture.build());
        database.getCollection("players").insertOne(new Document("uuid", "uuid-1").append("pid", 567));
        var bundle = new Bundle(Locale.ENGLISH);
        bundle.addSource(new Fi("src/main/resources/bundles"));
        storage = RealStorageExecutor.create();
        check = new BanCheck(repository, bundle, config, new Async(storage, Runnable::run),
                org.mockito.Mockito.mock(org.xcore.plugin.security.alts.AltsGuard.class),
                new org.xcore.plugin.config.TomlXcoreConfig());
    }

    @AfterEach
    void tearDown() {
        storage.shutdown();
        varsState.restore();
    }

    @Test
    void nextJoinHealsAnOldWritersReplacementAndExistingIdSurvivesLaterJoins() {
        var bans = database.getCollection("bans");
        bans.insertOne(legacyBan("uuid-1"));

        assertThat(reason()).contains("Ban: B-1", "Player ID: 567", "Quote B-1 in your appeal.", "Time left:", "Expires:");
        assertThat(bans.find().first().get("ban_id")).isInstanceOf(Integer.class).isEqualTo(1);
        assertThat(reason()).contains("Ban: B-1");
        assertThat(database.getCollection("counters").find().first().getInteger("seq")).isEqualTo(1);
        var id = bans.find().first().get("_id");
        bans.replaceOne(new Document("_id", id), legacyBan("uuid-1"));

        assertThat(reason()).contains("Ban: B-2", "Player ID: 567");
        assertThat(bans.find().first().getInteger("ban_id")).isEqualTo(2);
        assertThat(reason()).contains("Ban: B-2");
        assertThat(database.getCollection("counters").find().first().getInteger("seq")).isEqualTo(2);
    }

    @Test
    void permanentDatabaseBanStillShowsBanIdentityWithoutAnExpiry() {
        var ban = legacyBan("uuid-1");
        ban.remove("expire_date");
        database.getCollection("bans").insertOne(ban);

        assertThat(reason()).contains("permanently banned", "Ban: B-1", "Player ID: 567", "Permanent")
                .doesNotContain("temporarily", "Expires:", "Time left:");
    }

    @Test
    void addressBanOfAnUnknownPlayerShowsUnknownPid() {
        database.getCollection("bans").insertOne(legacyBan(null).append("ip", "1.2.3.4"));

        assertThat(reason()).contains("Ban: B-1", "Player ID: -");
    }

    @Test
    void vanillaBanShowsKnownPidWithoutDatabaseBanNumber() {
        when(admins.isIPBanned("1.2.3.4")).thenReturn(true);

        assertThat(reason()).contains("Player ID: 567").doesNotContain("B-");
        assertThat(database.getCollection("counters").countDocuments()).isZero();
    }

    @Test
    void vanillaBanOfAnUnknownPlayerShowsDash() {
        database.getCollection("players").drop();
        when(admins.isIPBanned("1.2.3.4")).thenReturn(true);

        assertThat(reason()).contains("Player ID: -");
    }

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {
            "uuid-1, -,       uuid-1, -", // both on the account
            "-,      1.2.3.4, uuid-1, -", // expired on the address
            "uuid-1, -,       -,      1.2.3.4", // expired on the account
            "-,      1.2.3.4, -,      1.2.3.4"})
    void aBanThatHoldsBesideAnExpiredOneRefusesAndStays(String oldUuid, String oldIp, String uuid, String ip) {
        for (var until : Arrays.asList(null, Date.from(Instant.now().plusSeconds(3600)))) {
            var bans = database.getCollection("bans");
            bans.deleteMany(new Document());
            bans.insertOne(expiredBan(oldUuid).append("ip", oldIp));
            bans.insertOne(legacyBan(uuid).append("ip", ip).append("reason", "Still holds").append("expire_date", until));

            assertThat(reason()).contains("Still holds");
            assertThat(reason()).contains("Still holds");
            verify(admins, never()).unbanPlayerID(any());
            verify(admins, never()).unbanPlayerIP(any());
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aBanStoredBetweenTheLookupAndTheCleanUpRefusesAndStays(boolean inPlaceOfTheOld) {
        var bans = database.getCollection("bans");
        bans.insertOne(expiredBan("uuid-1"));
        doAnswer(lookup -> {
            var read = lookup.callRealMethod();
            if (inPlaceOfTheOld) repository.save(BanData.builder().uuid("uuid-1").reason("New").build());
            else bans.insertOne(legacyBan(null).append("ip", "1.2.3.4").append("reason", "New"));
            return read;
        }).when(repository).find(any(), any());

        assertThat(reason()).contains("New");
        assertThat(bans.find()).extracting(ban -> ban.getString("reason")).contains("New");
    }

    @Test
    void anExpiredBanIsLiftedOnceTheBanOfTheSameAddressIsGone() {
        var bans = database.getCollection("bans");
        bans.insertOne(expiredBan("uuid-1"));
        bans.insertOne(legacyBan("other").append("ip", "1.2.3.4").append("reason", "Still holds"));
        when(admins.isIDBanned("uuid-1")).thenReturn(true);

        assertThat(reason()).contains("Still holds");
        verify(admins, never()).unbanPlayerID(any());

        bans.deleteOne(new Document("uuid", "other"));
        assertThat(join()).isSameAs(AccessResult.Allowed.INSTANCE);
        verify(admins).unbanPlayerID("uuid-1");
        assertThat(bans.countDocuments()).isZero();
    }

    @Test
    void anExpiredBanDoesNotLetAPlayerPastASubnetBan() {
        database.getCollection("bans").insertOne(expiredBan("uuid-1"));
        when(admins.isSubnetBanned("1.2.3.4")).thenReturn(true);

        assertThat(join()).isInstanceOf(AccessResult.Denied.class);
    }

    @Test
    void anExpiredBanAloneIsDeletedAndRefusesNobody() {
        database.getCollection("bans").insertOne(expiredBan("uuid-1"));
        when(admins.isIDBanned("uuid-1")).thenReturn(true);

        assertThat(join()).isSameAs(AccessResult.Allowed.INSTANCE);
        verify(admins).unbanPlayerID("uuid-1");
        assertThat(database.getCollection("bans").countDocuments()).isZero();
    }

    @Test
    void anExpiredBanOfSomebodyElsesAddressLeavesTheBanOfTheirAccount() {
        var bans = database.getCollection("bans");
        bans.insertOne(expiredBan("other").append("ip", "1.2.3.4"));
        bans.insertOne(legacyBan("other").append("reason", "Still holds"));

        assertThat(join()).isSameAs(AccessResult.Allowed.INSTANCE);
        assertThat(bans.find()).extracting(ban -> ban.getString("reason")).containsExactly("Still holds");
    }

    @Test
    void readOnlyAnExpiredBanStaysAndRefusesNobodyWhileOneThatHoldsDoes() {
        config.database.readOnly = true;
        var bans = database.getCollection("bans");
        bans.insertOne(expiredBan("uuid-1"));

        assertThat(join()).isSameAs(AccessResult.Allowed.INSTANCE);
        assertThat(bans.countDocuments()).isEqualTo(1);

        bans.insertOne(legacyBan("uuid-1").append("reason", "Still holds"));
        assertThat(reason()).contains("Still holds");
        assertThat(bans.countDocuments()).isEqualTo(2);
    }

    private AccessResult join() {
        return check.check(new IngressChecksTestSupport.DummyConnection("1.2.3.4"), IngressChecksTestSupport.newPacket());
    }

    private String reason() {
        var result = join();
        assertThat(result).isInstanceOf(AccessResult.Denied.class);
        return Strings.stripColors(((AccessResult.Denied) result).reason());
    }

    private static Document expiredBan(String uuid) {
        return legacyBan(uuid).append("expire_date", Date.from(Instant.now().minusSeconds(1)));
    }

    private static Document legacyBan(String uuid) {
        return new Document("uuid", uuid).append("name", "Player").append("admin_name", "Admin")
                .append("reason", "Griefing").append("expire_date", Date.from(Instant.now().plusSeconds(3600)));
    }
}
