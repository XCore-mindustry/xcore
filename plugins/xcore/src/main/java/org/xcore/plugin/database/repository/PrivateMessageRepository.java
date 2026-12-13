package org.xcore.plugin.database.repository;

import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.Sorts;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.database.MongoAsync;
import org.xcore.plugin.database.ReactiveMongoStore;
import org.xcore.plugin.model.PrivateMessage;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

import static com.mongodb.client.model.Filters.eq;
import static com.mongodb.client.model.Updates.combine;
import static com.mongodb.client.model.Updates.set;

@Singleton
public class PrivateMessageRepository extends DataRepository<PrivateMessage> {

    @Inject
    public PrivateMessageRepository(MongoDatabase database, ReactiveMongoStore reactiveMongoStore, TomlSecretsConfig secretsConfig) {
        super(database, reactiveMongoStore, "private_messages", PrivateMessage.class, secretsConfig);

        collection.createIndex(
                new Document("to_uuid", 1)
                        .append("recipient_deleted", 1)
                        .append("created_at", -1)
        );
        collection.createIndex(
                new Document("to_uuid", 1)
                        .append("recipient_deleted", 1)
                        .append("read_at", 1)
                        .append("created_at", -1)
        );
        collection.createIndex(new Document("from_uuid", 1).append("created_at", -1));
        collection.createIndex(new Document("to_uuid", 1).append("from_uuid", 1).append("created_at", -1), new IndexOptions());
    }

    public CompletionStage<List<PrivateMessage>> findInboxAsync(String uuid, int skip, int limit) {
        return MongoAsync.list(reactiveCollection.find(inboxFilter(uuid))
                .sort(Sorts.descending("created_at", "_id"))
                .skip(skip)
                .limit(limit));
    }

    public CompletionStage<Long> countInboxAsync(String uuid) {
        return MongoAsync.first(reactiveCollection.countDocuments(inboxFilter(uuid)));
    }

    public long countUnread(String uuid) {
        return collection.countDocuments(Filters.and(
                eq("to_uuid", uuid),
                eq("recipient_deleted", false),
                eq("read_at", 0L)
        ));
    }

    public CompletionStage<Long> countUnreadAsync(String uuid) {
        return MongoAsync.first(reactiveCollection.countDocuments(Filters.and(
                eq("to_uuid", uuid),
                eq("recipient_deleted", false),
                eq("read_at", 0L)
        )));
    }

    public CompletionStage<Boolean> markReadAsync(ObjectId id, String uuid, long time) {
        if (isReadOnly()) return CompletableFuture.completedFuture(false);
        return MongoAsync.first(reactiveCollection.updateOne(
                Filters.and(inboxFilter(uuid), eq("_id", id), eq("read_at", 0L)),
                combine(set("read_at", time), set("updated_at", time))))
                .thenApply(result -> result.getModifiedCount() > 0);
    }

    public CompletionStage<Boolean> softDeleteAsync(ObjectId id, String uuid) {
        if (isReadOnly()) return CompletableFuture.completedFuture(false);
        return MongoAsync.first(reactiveCollection.updateOne(
                Filters.and(inboxFilter(uuid), eq("_id", id)),
                combine(set("recipient_deleted", true), set("updated_at", System.currentTimeMillis()))))
                .thenApply(result -> result.getModifiedCount() > 0);
    }

    public PrivateMessage findLatestConversationMessage(String uuid) {
        return collection.find(Filters.or(
                        Filters.and(eq("to_uuid", uuid), eq("recipient_deleted", false)),
                        eq("from_uuid", uuid)
                ))
                .sort(Sorts.descending("created_at", "_id"))
                .first();
    }

    private org.bson.conversions.Bson inboxFilter(String uuid) {
        return Filters.and(
                eq("to_uuid", uuid),
                eq("recipient_deleted", false)
        );
    }
}
