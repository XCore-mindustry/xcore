package org.xcore.plugin.database.repository;

import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Updates;
import com.mongodb.reactivestreams.client.MongoCollection;
import jakarta.inject.Singleton;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.database.MongoAsync;
import org.xcore.plugin.database.ReactiveMongoStore;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

import static com.mongodb.client.model.Filters.eq;

/**
 * The {@code online}, {@code online_since} and {@code online_server} fields of the players
 * collection. The Discord bot and the website read them; friends read live presence from Redis.
 * <p>
 * Every write names the server it comes from, so one server can never clear a flag that
 * another server owns.
 */
@Singleton
public class PlayerPresenceRepository {

    private final MongoCollection<Document> players;
    private final TomlSecretsConfig secretsConfig;

    public PlayerPresenceRepository(ReactiveMongoStore store, TomlSecretsConfig secretsConfig) {
        this.players = store.collection("players", Document.class);
        this.secretsConfig = secretsConfig;
    }

    /** Marks a player as online on {@code server}. */
    public CompletionStage<Boolean> markOnlineAsync(String uuid, String server) {
        if (uuid == null || uuid.isBlank() || readOnly()) {
            return CompletableFuture.completedFuture(false);
        }

        long now = System.currentTimeMillis();
        return MongoAsync.first(players.updateOne(eq("uuid", uuid), Updates.combine(
                Updates.set("online", true),
                Updates.set("online_since", now),
                Updates.set("online_server", server == null ? "" : server),
                Updates.set("updated_at", now)
        ))).thenApply(result -> result != null && result.getMatchedCount() > 0);
    }

    /**
     * Marks a player as offline, but only while the record still names {@code server}.
     * <p>
     * A player who switches servers can be registered by the new one before the old one has
     * handled the disconnect, so an unconditional write would mark them offline mid-game.
     */
    public CompletionStage<Boolean> markOfflineAsync(String uuid, String server) {
        if (uuid == null || uuid.isBlank() || readOnly()) {
            return CompletableFuture.completedFuture(false);
        }

        return MongoAsync.first(players.updateOne(
                Filters.and(eq("uuid", uuid), eq("online_server", server == null ? "" : server)),
                Updates.combine(offline(), Updates.set("updated_at", System.currentTimeMillis()))
        )).thenApply(result -> result != null && result.getModifiedCount() > 0);
    }

    /**
     * Clears the flags a previous process of {@code server} left behind. Players on the other
     * servers of the network keep theirs.
     */
    public CompletionStage<Long> clearServerAsync(String server) {
        if (readOnly()) {
            return CompletableFuture.completedFuture(0L);
        }

        return MongoAsync.first(players.updateMany(
                Filters.and(eq("online", true), eq("online_server", server == null ? "" : server)),
                offline()
        )).thenApply(result -> result == null ? 0L : result.getModifiedCount());
    }

    private boolean readOnly() {
        return secretsConfig.database != null && secretsConfig.database.readOnly;
    }

    private static Bson offline() {
        return Updates.combine(
                Updates.set("online", false),
                Updates.set("online_since", 0L),
                Updates.set("online_server", "")
        );
    }
}
