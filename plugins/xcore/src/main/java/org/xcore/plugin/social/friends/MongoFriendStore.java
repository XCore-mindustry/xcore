package org.xcore.plugin.social.friends;

import com.mongodb.MongoWriteException;
import com.mongodb.client.ClientSession;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.ReplaceOptions;
import com.mongodb.client.model.Updates;
import jakarta.inject.Singleton;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.config.TomlSecretsConfig;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import static com.mongodb.client.model.Filters.and;
import static com.mongodb.client.model.Filters.eq;
import static com.mongodb.client.model.Filters.in;
import static com.mongodb.client.model.Filters.or;

/**
 * Friendships in the {@code friendships} collection: {@code _id} is the pair's id, {@code a} and
 * {@code b} its players in order. Pending requests carry {@code expires_at}, a date a TTL index
 * removes them at.
 */
@Singleton
public class MongoFriendStore implements FriendStore {

    public static final String COLLECTION = "friendships";

    private static final int DUPLICATE_KEY = 11000;

    private final MongoCollection<Document> collection;
    private final TomlSecretsConfig secrets;

    public MongoFriendStore(MongoDatabase database, TomlSecretsConfig secrets) {
        this.collection = database.getCollection(COLLECTION, Document.class);
        this.secrets = secrets;
        // Read-only stores must not perform index-management writes during creation.
        if (!readOnly()) {
            collection.createIndex(new Document("a", 1).append("status", 1));
            collection.createIndex(new Document("b", 1).append("status", 1));
            collection.createIndex(new Document("expires_at", 1), new IndexOptions()
                    .expireAfter(0L, TimeUnit.SECONDS)
                    .partialFilterExpression(eq("status", Friendship.Status.PENDING.id())));
        }
    }

    @Override
    public Optional<Friendship> find(FriendPair pair, long now) {
        Document raw = collection.find(eq("_id", pair.id())).first();
        return Optional.ofNullable(raw).map(MongoFriendStore::friendship).filter(f -> !f.expired(now));
    }

    @Override
    public List<Friendship> listFor(String uuid, long now) {
        return read(null, uuid).stream().filter(f -> !f.expired(now)).toList();
    }

    @Override
    public boolean insert(Friendship request) {
        if (readOnly()) return false;
        try {
            collection.insertOne(raw(request));
            return true;
        } catch (MongoWriteException e) {
            if (e.getError().getCode() == DUPLICATE_KEY) {
                // A lapsed request the TTL monitor has not removed yet must not block a new one.
                Document lapsed = collection.findOneAndDelete(and(eq("_id", request.pair().id()),
                        eq("status", Friendship.Status.PENDING.id()),
                        com.mongodb.client.model.Filters.lte("expires_at", new Date(request.createdAt()))));
                if (lapsed != null) return insert(request);
                return false;
            }
            throw e;
        }
    }

    @Override
    public boolean accept(FriendPair pair, String requestedBy, long now) {
        if (readOnly()) return false;
        Bson pending = and(eq("_id", pair.id()), eq("status", Friendship.Status.PENDING.id()),
                eq("requested_by", requestedBy), com.mongodb.client.model.Filters.gt("expires_at", new Date(now)));
        return collection.updateOne(pending, Updates.combine(
                Updates.set("status", Friendship.Status.ACCEPTED.id()),
                Updates.set("accepted_at", now),
                Updates.unset("expires_at"))).getModifiedCount() > 0;
    }

    @Override
    public boolean deleteRequest(FriendPair pair, String requestedBy) {
        if (readOnly()) return false;
        return collection.deleteOne(and(eq("_id", pair.id()), eq("status", Friendship.Status.PENDING.id()),
                eq("requested_by", requestedBy))).getDeletedCount() > 0;
    }

    @Override
    public boolean delete(FriendPair pair) {
        if (readOnly()) return false;
        return collection.deleteOne(eq("_id", pair.id())).getDeletedCount() > 0;
    }

    @Override
    public int mergeAccounts(@Nullable ClientSession session, String sourceUuid, String targetUuid) {
        var plan = FriendshipMerge.plan(read(session, sourceUuid), read(session, targetUuid), sourceUuid, targetUuid,
                System.currentTimeMillis());
        if (!plan.deletes().isEmpty()) {
            Bson ids = in("_id", plan.deletes().stream().map(FriendPair::id).toList());
            if (session != null) collection.deleteMany(session, ids);
            else collection.deleteMany(ids);
        }
        var upsert = new ReplaceOptions().upsert(true);
        for (Friendship friendship : plan.writes()) {
            Bson id = eq("_id", friendship.pair().id());
            if (session != null) collection.replaceOne(session, id, raw(friendship), upsert);
            else collection.replaceOne(id, raw(friendship), upsert);
        }
        return plan.changes();
    }

    private List<Friendship> read(@Nullable ClientSession session, String uuid) {
        Bson filter = or(eq("a", uuid), eq("b", uuid));
        var found = session != null ? collection.find(session, filter) : collection.find(filter);
        List<Friendship> friendships = new ArrayList<>();
        for (Document raw : found) friendships.add(friendship(raw));
        return friendships;
    }

    private boolean readOnly() {
        return secrets.database != null && secrets.database.readOnly;
    }

    static Document raw(Friendship friendship) {
        Document raw = new Document("_id", friendship.pair().id())
                .append("a", friendship.pair().low())
                .append("b", friendship.pair().high())
                .append("status", friendship.status().id())
                .append("requested_by", friendship.requestedBy())
                .append("created_at", friendship.createdAt());
        if (friendship.accepted()) raw.append("accepted_at", friendship.acceptedAt());
        else raw.append("expires_at", new Date(friendship.expiresAt()));
        return raw;
    }

    static Friendship friendship(Document raw) {
        Date expires = raw.getDate("expires_at");
        return new Friendship(new FriendPair(raw.getString("a"), raw.getString("b")),
                Friendship.Status.parse(raw.getString("status")), raw.getString("requested_by"),
                number(raw.get("created_at")), number(raw.get("accepted_at")),
                expires == null ? 0L : expires.getTime());
    }

    private static long number(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }
}
