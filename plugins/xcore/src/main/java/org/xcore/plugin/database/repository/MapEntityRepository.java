package org.xcore.plugin.database.repository;

import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.IndexOptions;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.bson.Document;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.database.ReactiveMongoStore;
import org.xcore.plugin.map.domain.MapEntity;

/**
 * Repository for persistent {@link MapEntity} records in MongoDB collection {@code "map_entities"}.
 * The plugin only creates the collection's indexes here; nothing in it queries the collection yet.
 */
@Singleton
public class MapEntityRepository extends DataRepository<MapEntity> {

    @Inject
    public MapEntityRepository(MongoDatabase database,
                               ReactiveMongoStore reactiveMongoStore,
                               TomlSecretsConfig secretsConfig) {
        super(database, reactiveMongoStore, "map_entities", MapEntity.class, secretsConfig);

        collection.createIndex(
                new Document("content_hash", 1),
                new IndexOptions().sparse(true)
        );
        collection.createIndex(new Document("slug", 1));
        collection.createIndex(new Document("popularity", -1));
        collection.createIndex(new Document("reputation", -1));
    }
}
