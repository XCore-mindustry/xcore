package org.xcore.plugin.database;

import com.mongodb.reactivestreams.client.MongoClient;
import com.mongodb.reactivestreams.client.MongoClients;
import com.mongodb.reactivestreams.client.MongoCollection;
import com.mongodb.reactivestreams.client.MongoDatabase;
import io.avaje.inject.PreDestroy;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.xcore.plugin.config.TomlSecretsConfig;

/** Owns the native Reactive Streams MongoDB client used by async repositories. */
@Singleton
public class ReactiveMongoStore {
    private final MongoClient client;
    private final MongoDatabase database;

    @Inject
    public ReactiveMongoStore(TomlSecretsConfig config) {
        client = MongoClients.create(MongoFactory.settings(config));
        database = client.getDatabase(config.database.name);
    }

    public <T> MongoCollection<T> collection(String name, Class<T> documentClass) {
        return database.getCollection(name, documentClass);
    }

    @PreDestroy
    public void close() {
        client.close();
    }
}
