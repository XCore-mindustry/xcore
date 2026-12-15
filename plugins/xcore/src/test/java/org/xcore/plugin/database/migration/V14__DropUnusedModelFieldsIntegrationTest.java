package org.xcore.plugin.database.migration;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;
import org.bson.Document;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.ArrayList;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
class V14__DropUnusedModelFieldsIntegrationTest {
    @Container
    private static final GenericContainer<?> MONGO = new GenericContainer<>("mongo:7.0").withExposedPorts(27017);

    private static MongoClient client;

    @BeforeAll
    static void connect() {
        client = MongoClients.create("mongodb://" + MONGO.getHost() + ":" + MONGO.getMappedPort(27017));
    }

    @AfterAll
    static void disconnect() {
        if (client != null) client.close();
    }

    @Test
    void dropsTheFieldsAndIndexesOnlyWhereTheModelsWroteThem() {
        MongoDatabase database = client.getDatabase("v14_migration_test");
        database.drop();
        var players = database.getCollection("players");
        players.insertOne(new Document("_id", 1).append("uuid", "u1").append("created_at", 5L)
                .append("deleted_at", 5L).append("is_visible", false).append("visible", true).append("version", 1L));
        players.insertOne(new Document("_id", 2).append("uuid", "u2"));
        players.createIndex(new Document("version", -1));
        players.createIndex(new Document("is_visible", -1));
        players.createIndex(new Document("uuid", 1));
        // Not a model collection: its version is the migration counter and must stay.
        database.getCollection("settings").insertOne(new Document("_id", "migrations").append("version", 13));

        var migration = new V14__DropUnusedModelFields();
        migration.up(database);
        migration.up(database);

        assertThat(players.find(new Document("_id", 1)).first())
                .isEqualTo(new Document("_id", 1).append("uuid", "u1").append("created_at", 5L));
        assertThat(players.find(new Document("_id", 2)).first()).isEqualTo(new Document("_id", 2).append("uuid", "u2"));
        assertThat(players.listIndexes().map(index -> index.getString("name")).into(new ArrayList<>()))
                .containsExactlyInAnyOrder("_id_", "uuid_1");
        assertThat(database.getCollection("settings").find().first().getInteger("version")).isEqualTo(13);
    }
}
