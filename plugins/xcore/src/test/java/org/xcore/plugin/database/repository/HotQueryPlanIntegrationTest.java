package org.xcore.plugin.database.repository;

import com.mongodb.ExplainVerbosity;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;
import org.bson.Document;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.rating.match.MongoMatchStore;

import java.util.Date;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The lookups that run for every player or page view read only the documents they return. It checks
 * the documents examined, not a duration, so it does not depend on the machine.
 */
@Testcontainers(disabledWithoutDocker = true)
class HotQueryPlanIntegrationTest {
    private static final int DOCUMENTS = 200;

    @Container
    private static final GenericContainer<?> MONGO = new GenericContainer<>("mongo:7.0").withExposedPorts(27017);

    private static MongoClient client;
    private MongoDatabase database;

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
        database = client.getDatabase("hot_query_plan");
        database.drop();

        var mutes = new MuteDataRepositoryFixture();
        mutes.database = database;
        mutes.build();
        var audit = new AuditRecordRepositoryFixture();
        audit.database = database;
        audit.build();
        var games = new GameDataRepositoryFixture();
        games.database = database;
        games.build();
        new MongoMatchStore(database, new TomlSecretsConfig());
    }

    @ParameterizedTest(name = "{0} by {1}")
    @CsvSource({
            "mutes, uuid",
            "moderation_audit, audit_id",
            "rating_matches, match_id",
            "rating_matches, participants.uuid",
    })
    void lookupReadsOnlyWhatItReturns(String collection, String field) {
        database.getCollection(collection).insertMany(IntStream.range(0, DOCUMENTS)
                .mapToObj(i -> document(field, "value-" + i)).toList());

        var stats = database.getCollection(collection).find(new Document(field, "value-" + (DOCUMENTS - 1)))
                .explain(ExplainVerbosity.EXECUTION_STATS).get("executionStats", Document.class);

        assertThat(stats.getInteger("nReturned")).isEqualTo(1);
        assertThat(stats.getInteger("totalDocsExamined")).isEqualTo(1);
    }

    /** The two reads of the website's list of all matches: {@code wholeFeed} in {@code web/src/lib/server/match-feed.ts}. */
    @Test
    void newestMatchesAreReadWithoutTheHistory() {
        var games = database.getCollection("games_v2");
        games.insertMany(IntStream.range(0, DOCUMENTS).mapToObj(i -> new Document("match_id", "match-" + i)
                .append("started_at", 1_000L + i).append("player_stats", List.of(new Document("uuid", "a")))).toList());
        var ratings = database.getCollection("rating_matches");
        ratings.insertMany(IntStream.range(0, DOCUMENTS).mapToObj(i -> new Document("match_id", "match-" + i)
                .append("started_at", new Date(1_000L + i))).toList());

        var newest = games.find(new Document("player_stats.0", new Document("$exists", true))
                        .append("started_at", new Document("$gt", 0)))
                .sort(new Document("started_at", -1)).skip(24).limit(1)
                .explain(ExplainVerbosity.EXECUTION_STATS).get("executionStats", Document.class);
        var since = ratings.find(new Document("started_at",
                        new Document("$not", new Document("$lt", new Date(1_000L + DOCUMENTS - 25)))))
                .explain(ExplainVerbosity.EXECUTION_STATS).get("executionStats", Document.class);

        assertThat(newest.getInteger("totalDocsExamined")).isEqualTo(25);
        assertThat(since.getInteger("nReturned")).isEqualTo(25);
        assertThat(since.getInteger("totalDocsExamined")).isEqualTo(25);
    }

    /**
     * The reads of one ladder's list: {@code listMatches} in {@code web/src/lib/server/stats.ts} and
     * {@link MongoMatchStore#recent}.
     */
    @Test
    void newestMatchesOfALadderAreReadWithoutItsHistory() {
        var ratings = database.getCollection("rating_matches");
        // Four matches share each end time, so a page ends inside a tie. The IDs do not follow the insertion order.
        ratings.insertMany(IntStream.range(0, DOCUMENTS).mapToObj(i -> new Document("_id", "duel:" + (i * 37) % DOCUMENTS)
                .append("ladder", "duel").append("ended_at", new Date(1_000L + i / 4))
                .append("participants", List.of(new Document("uuid", "a"), new Document("uuid", "b" + i)))).toList());
        var newestFirst = new Document("ended_at", -1).append("_id", -1);
        var ladder = new Document("ladder", "duel");

        var page = ratings.find(ladder).sort(newestFirst).limit(25)
                .explain(ExplainVerbosity.EXECUTION_STATS).get("executionStats", Document.class);
        // countDocuments runs this aggregation. A match has one entry in an index without the participants.
        var count = database.runCommand(new Document("explain", new Document("aggregate", "rating_matches")
                .append("pipeline", List.of(
                        new Document("$match", new Document(ladder).append("ended_at", new Document("$gte", new Date(-8_640_000_000_000_000L)))),
                        new Document("$group", new Document("_id", 1).append("n", new Document("$sum", 1)))))
                .append("cursor", new Document())).append("verbosity", "executionStats"));

        assertThat(page.getInteger("nReturned")).isEqualTo(25);
        assertThat(page.getInteger("totalDocsExamined")).isEqualTo(25);
        var counted = executionStats(count);
        assertThat(counted.getInteger("totalDocsExamined")).isZero();
        assertThat(counted.getInteger("totalKeysExamined")).isLessThanOrEqualTo(DOCUMENTS + 1);
    }

    /** An aggregation reports its plan at the top or inside its first stage, by the engine that ran it. */
    private static Document executionStats(Document explained) {
        return explained.containsKey("executionStats")
                ? explained.get("executionStats", Document.class)
                : explained.getList("stages", Document.class).getFirst().get("$cursor", Document.class)
                        .get("executionStats", Document.class);
    }

    private static Document document(String field, String value) {
        return field.equals("participants.uuid")
                ? new Document("participants", List.of(new Document("uuid", value)))
                : new Document(field, value);
    }
}
