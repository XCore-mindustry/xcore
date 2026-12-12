package org.xcore.plugin.database;

import com.mongodb.ConnectionString;
import com.mongodb.MongoClientSettings;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;
import io.avaje.inject.Bean;
import io.avaje.inject.Factory;
import org.bson.codecs.pojo.PojoCodecProvider;
import org.xcore.plugin.common.PLog;
import org.xcore.plugin.config.TomlSecretsConfig;

import static com.mongodb.MongoClientSettings.getDefaultCodecRegistry;
import static org.bson.codecs.configuration.CodecRegistries.fromProviders;
import static org.bson.codecs.configuration.CodecRegistries.fromRegistries;

/** The blocking client, for storage threads: migrations, transactions and lookups made there. */
@Factory
public class MongoFactory {

    private final TomlSecretsConfig config;

    public MongoFactory(TomlSecretsConfig config) {
        this.config = config;
    }

    /** Both clients must read and write the same documents. */
    static MongoClientSettings settings(TomlSecretsConfig config) {
        return MongoClientSettings.builder()
                .applyConnectionString(new ConnectionString(config.database.mongoConnectionString))
                .codecRegistry(fromRegistries(getDefaultCodecRegistry(),
                        fromProviders(PojoCodecProvider.builder().automatic(true).build())))
                .build();
    }

    @Bean
    public MongoClient mongoClient() {
        return MongoClients.create(settings(config));
    }

    @Bean
    public MongoDatabase mongoDatabase(MongoClient client) {
        PLog.info("MongoDB: using database '@'", config.database.name);
        return client.getDatabase(config.database.name);
    }
}
