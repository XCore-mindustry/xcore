package org.xcore.plugin.database.repository;

import com.mongodb.ErrorCategory;
import com.mongodb.MongoException;
import com.mongodb.MongoWriteException;
import com.mongodb.client.ClientSession;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.FindOneAndUpdateOptions;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.ReturnDocument;
import jakarta.inject.Singleton;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.common.PLog;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.database.ReactiveMongoStore;
import org.xcore.plugin.model.WarnData;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static com.mongodb.client.model.Filters.and;
import static com.mongodb.client.model.Filters.eq;
import static com.mongodb.client.model.Filters.gt;
import static com.mongodb.client.model.Filters.in;
import static com.mongodb.client.model.Sorts.ascending;
import static com.mongodb.client.model.Updates.combine;
import static com.mongodb.client.model.Updates.set;
import static com.mongodb.client.model.Updates.unset;

/**
 * The {@code warns} collection: one document per active warn, written by the plugin alone (see
 * protocol/storage/schemas/warns.v1.json). MongoDB deletes a warn soon after it expires, so every
 * read also compares {@code expire_date} with the clock. All methods block.
 */
@Singleton
public class WarnDataRepository extends DataRepository<WarnData> {

    public WarnDataRepository(MongoDatabase database, ReactiveMongoStore reactiveMongoStore, TomlSecretsConfig secretsConfig) {
        super(database, reactiveMongoStore, "warns", WarnData.class, secretsConfig);
        if (!isReadOnly()) {
            collection.createIndex(new Document("uuid", 1));
            collection.createIndex(new Document("warn_id", 1), new IndexOptions().unique(true));
            collection.createIndex(new Document("request_id", 1), new IndexOptions().unique(true)
                    .partialFilterExpression(new Document("request_id", new Document("$type", "string"))));
            collection.createIndex(new Document("expire_date", 1), new IndexOptions().expireAfter(0L, TimeUnit.SECONDS));
        }
    }

    /**
     * Stores the warn under the next number and returns it. When its {@code requestId} was carried
     * out before, nothing is stored and the warn of that request is returned instead.
     */
    public WarnData insertOnce(WarnData warn) {
        var earlier = findByRequestId(warn.requestId);
        if (earlier != null) return earlier;

        warn.warnId = nextWarnId();
        try {
            save(warn);
            return warn;
        } catch (MongoWriteException error) {
            // Another server may be carrying out the same request right now.
            var concurrent = error.getError().getCategory() == ErrorCategory.DUPLICATE_KEY ? findByRequestId(warn.requestId) : null;
            if (concurrent == null) throw error;
            return concurrent;
        }
    }

    /** The active warn with this number, or null. */
    public @Nullable WarnData findActive(int warnId) {
        return collection.find(and(eq("warn_id", warnId), active())).first();
    }

    /** The player's active warns, oldest first. */
    public List<WarnData> activeOf(String uuid) {
        return collection.find(and(eq("uuid", uuid), active())).sort(ascending("warn_id")).into(new ArrayList<>());
    }

    /** Takes back an active warn. Returns it, or null when no active warn has this number. */
    public @Nullable WarnData deleteActive(int warnId) {
        return isReadOnly() ? null : collection.findOneAndDelete(and(eq("warn_id", warnId), active()));
    }

    /**
     * The player's active warns they have not been shown yet, marked as shown now. A warn is
     * returned to one caller only, whichever server it is on. If the store fails halfway, those
     * marked so far are returned: the caller shows them, and the rest stay unseen.
     */
    public List<WarnData> claimUnseen(String uuid) {
        if (isReadOnly()) return List.of();
        var claimed = new ArrayList<WarnData>();
        var unseen = collection.find(and(eq("uuid", uuid), eq("seen_at", null), active())).sort(ascending("warn_id"));
        for (var warn : unseen.into(new ArrayList<>())) {
            try {
                var result = collection.updateOne(and(eq("_id", warn.id), eq("seen_at", null)), set("seen_at", Instant.now()));
                if (result.getModifiedCount() > 0) claimed.add(warn);
            } catch (MongoException error) {
                if (claimed.isEmpty()) throw error;
                PLog.err("Could not mark warn " + warn.warnId + " as seen", error);
                break;
            }
        }
        return claimed;
    }

    /** Undoes {@link #claimUnseen} for warns the player left without seeing. */
    public void markUnseen(List<WarnData> warns) {
        collection.updateMany(in("_id", warns.stream().map(warn -> warn.id).toList()), unset("seen_at"));
    }

    /** Moves every warn of the account a merge closes to the account that survives. Returns how many moved. */
    public long moveForMerge(@Nullable ClientSession session, PunishmentTransfer transfer) {
        if (isReadOnly()) throw new IllegalStateException("Cannot move warns in Read-Only mode");
        var source = eq("uuid", transfer.sourceUuid());
        var moved = combine(set("uuid", transfer.targetUuid()), set("pid", transfer.survivingPid()),
                set("name", transfer.targetName()));
        var result = session == null ? collection.updateMany(source, moved) : collection.updateMany(session, source, moved);
        return result.getModifiedCount();
    }

    private @Nullable WarnData findByRequestId(@Nullable String requestId) {
        return requestId == null ? null : collection.find(eq("request_id", requestId)).first();
    }

    private int nextWarnId() {
        var counter = database.getCollection("counters").findOneAndUpdate(eq("_id", "warn_id"),
                new Document("$inc", new Document("seq", 1)),
                new FindOneAndUpdateOptions().upsert(true).returnDocument(ReturnDocument.AFTER));
        return Math.toIntExact(((Number) counter.get("seq")).longValue());
    }

    private static Bson active() {
        return gt("expire_date", Instant.now());
    }
}
