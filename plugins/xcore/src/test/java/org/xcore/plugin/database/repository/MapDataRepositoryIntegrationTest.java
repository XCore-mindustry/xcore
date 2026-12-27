package org.xcore.plugin.database.repository;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import org.bson.codecs.pojo.PojoCodecProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.xcore.plugin.model.MapData;

import static com.mongodb.MongoClientSettings.getDefaultCodecRegistry;
import static org.assertj.core.api.Assertions.assertThat;
import static org.bson.codecs.configuration.CodecRegistries.fromProviders;
import static org.bson.codecs.configuration.CodecRegistries.fromRegistries;

@Testcontainers(disabledWithoutDocker = true)
class MapDataRepositoryIntegrationTest {
    @Container
    private static final GenericContainer<?> MONGO = new GenericContainer<>("mongo:7.0")
            .withExposedPorts(27017);

    @Test
    @DisplayName("a vote, a skip, a decay and another server's game are kept when they land while a game is recorded")
    void aGameIsAddedToWhatChangedMeanwhile() {
        try (MongoClient client = MongoClients.create("mongodb://" + MONGO.getHost() + ":" + MONGO.getMappedPort(27017))) {
            var maps = new MapDataRepositoryFixture();
            maps.database = client.getDatabase("map_stats_test").withCodecRegistry(fromRegistries(
                    getDefaultCodecRegistry(), fromProviders(PojoCodecProvider.builder().automatic(true).build())));
            var repository = maps.build();
            MapData first = repository.findOrCreate("Arena", "arena.msav", "Author", "pvp");
            repository.bumpPopularity(first.id, 10);

            MapData here = repository.findOrCreate("Arena", "arena.msav", "Author", "pvp");
            MapData elsewhere = repository.findOrCreate("Arena", "arena.msav", "Author", "pvp");
            repository.bumpPopularity(first.id, 2);
            repository.markSkip(first.id);
            repository.decayPopularity(0.5);
            elsewhere.registerGame(300_000, false, "pvp", "Author");
            assertThat(repository.registerGameStats(elsewhere, 0.5, -0.5)).isTrue();
            here.registerGame(300_000, true, "pvp", "Author");
            assertThat(repository.registerGameStats(here, 2.0, -2.0)).isTrue();

            MapData stored = repository.findOrCreate("Arena", "arena.msav", "Author", "pvp");
            assertThat(stored.popularity).isEqualTo(10 + 2 - 1 - 0.5 + 0.5 + 2);
            assertThat(stored.interest).isEqualTo(-0.5 - 0.5 - 2);
            assertThat(stored.playedTimes).isEqualTo(2);
            assertThat(stored.playedTimesYear).isEqualTo(2);
            assertThat(stored.averageGameTime).isEqualTo(300_000);
        }
    }
}
