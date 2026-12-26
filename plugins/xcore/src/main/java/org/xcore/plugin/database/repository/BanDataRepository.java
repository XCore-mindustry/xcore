package org.xcore.plugin.database.repository;

import arc.util.Log;
import com.mongodb.client.ClientSession;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.FindOneAndUpdateOptions;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.ReplaceOptions;
import com.mongodb.client.model.ReturnDocument;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.database.MongoAsync;
import org.xcore.plugin.database.MongoUtils;
import org.xcore.plugin.database.PagedDataResult;
import org.xcore.plugin.database.ReactiveMongoStore;
import org.xcore.plugin.model.BanData;
import org.xcore.plugin.model.PlayerPids;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;

import static com.mongodb.client.model.Filters.and;
import static com.mongodb.client.model.Filters.eq;
import static com.mongodb.client.model.Filters.exists;
import static com.mongodb.client.model.Filters.gt;
import static com.mongodb.client.model.Filters.in;
import static com.mongodb.client.model.Filters.lte;
import static com.mongodb.client.model.Filters.ne;
import static com.mongodb.client.model.Filters.or;
import static com.mongodb.client.model.Updates.set;
import static com.mongodb.client.model.Updates.unset;

@Singleton
public class BanDataRepository extends DataRepository<BanData> {

    private final com.mongodb.reactivestreams.client.MongoCollection<Document> reactiveCounters;
    private final com.mongodb.reactivestreams.client.MongoCollection<Document> reactivePlayers;

    @Inject
    public BanDataRepository(MongoDatabase database, ReactiveMongoStore reactiveMongoStore, TomlSecretsConfig secretsConfig) {
        super(database, reactiveMongoStore, "bans", BanData.class, secretsConfig);
        reactiveCounters = reactiveMongoStore.collection("counters", Document.class);
        reactivePlayers = reactiveMongoStore.collection("players", Document.class);
        if (!isReadOnly()) {
            // BanCheck looks every connection up by uuid or ip ($or), and the alts ledger reads
            // active bans by uuid: without these each join scanned the whole collection.
            collection.createIndex(new Document("uuid", 1));
            collection.createIndex(new Document("ip", 1), new IndexOptions().sparse(true));
        }
    }

    public int nextBanId() {
        return nextBanId(null);
    }

    private int nextBanId(com.mongodb.client.ClientSession session) {
        if (isReadOnly()) {
            throw new IllegalStateException("Cannot allocate ban IDs in Read-Only mode");
        }
        var counters = database.getCollection("counters");
        var filter = new Document("_id", "ban_id");
        var update = new Document("$inc", new Document("seq", 1));
        var options = new FindOneAndUpdateOptions().upsert(true).returnDocument(ReturnDocument.AFTER);
        return counterValue(session == null
                ? counters.findOneAndUpdate(filter, update, options)
                : counters.findOneAndUpdate(session, filter, update, options));
    }

    private static int counterValue(Document counter) {
        int value = Math.toIntExact(((Number) counter.get("seq")).longValue());
        if (value < 1) {
            throw new IllegalStateException("Ban ID counter must be positive");
        }
        return value;
    }

    /**
     * The account merge's copy of a ban (see {@link #transferPunishment}). The copy gets the next ban
     * number and takes the IP with it: the original keeps banning the old uuid, and lifting the copy
     * lifts the IP as well. Returns whether a ban was copied.
     */
    public boolean transferForMerge(@Nullable ClientSession session, PunishmentTransfer transfer) {
        var source = transferPunishment(session, transfer, copy -> copy.put("ban_id", nextBanId(session)));
        if (source == null) return false;
        var raw = collection.withDocumentClass(Document.class);
        if (session == null) raw.updateOne(eq("_id", source.get("_id")), unset("ip"));
        else raw.updateOne(session, eq("_id", source.get("_id")), unset("ip"));
        return true;
    }

    public BanData findByBanId(int banId) {
        return collection.find(eq("ban_id", banId)).first();
    }

    public Integer findPlayerPid(String uuid) {
        if (uuid == null || uuid.isBlank()) return null;
        var player = database.getCollection("players").find(eq("uuid", uuid))
                .projection(new Document("pid", 1)).first();
        return player == null ? null : PlayerPids.orNull(player.getInteger("pid"));
    }

    public void assignBanIdIfMissing(BanData ban) {
        if (ban == null || ban.id == null || isReadOnly()) return;
        if (ban.banId == null) {
            int candidate = nextBanId();
            var assigned = collection.findOneAndUpdate(
                    and(eq("_id", ban.id), exists("ban_id", false)), set("ban_id", candidate),
                    new FindOneAndUpdateOptions().returnDocument(ReturnDocument.AFTER));
            // A competing reader may have won. Use its ID, never our unused candidate.
            var current = assigned != null ? assigned : findById(ban.id);
            if (current != null) {
                ban.banId = current.banId;
                ban.pid = current.pid;
            }
        }
        if (!PlayerPids.isAssigned(ban.pid)) {
            Integer pid = findPlayerPid(ban.uuid);
            if (pid != null) {
                collection.updateOne(and(eq("_id", ban.id), eq("pid", null)), set("pid", pid));
                var current = findById(ban.id);
                if (current != null) ban.pid = current.pid;
            }
        }
    }

    public BanData find(String uuid, String ip) {
        return find(null, uuid, ip);
    }

    public BanData find(com.mongodb.client.ClientSession session, String uuid, String ip) {
        var filter = identifierFilter(uuid, ip);
        if (filter == null) {
            return null;
        }
        if (session != null) {
            return collection.find(session, filter).first();
        }
        return collection.find(filter).first();
    }

    public CompletionStage<BanData> findAsync(String uuid, String ip) {
        var filter = identifierFilter(uuid, ip);
        if (filter == null) {
            return CompletableFuture.completedFuture(null);
        }
        return MongoAsync.first(reactiveCollection.find(filter));
    }

    @Override
    public boolean save(BanData data) {
        return save(null, data);
    }

    public boolean save(com.mongodb.client.ClientSession session, BanData data) {
        if (data == null) {
            return false;
        }
        if (isReadOnly()) {
            Log.warn("[XCore-DB] Database is in Read-Only mode. Save ignored for @", data.getClass().getSimpleName());
            return false;
        }

        var filter = identifierFilter(data.uuid, data.ip);
        if (filter == null) {
            return false;
        }

        if (data.banId == null) data.banId = nextBanId(session);
        if (!PlayerPids.isAssigned(data.pid)) data.pid = findPlayerPid(data.uuid);

        if (session != null) {
            collection.replaceOne(session, filter, data, new ReplaceOptions().upsert(true));
        } else {
            collection.replaceOne(filter, data, new ReplaceOptions().upsert(true));
        }
        return true;
    }

    @Override
    public CompletionStage<Boolean> saveAsync(BanData data) {
        if (data == null) {
            return CompletableFuture.completedFuture(false);
        }
        if (isReadOnly()) {
            Log.warn("[XCore-DB] Database is in Read-Only mode. Save ignored for @", data.getClass().getSimpleName());
            return CompletableFuture.completedFuture(false);
        }

        var filter = identifierFilter(data.uuid, data.ip);
        if (filter == null) {
            return CompletableFuture.completedFuture(false);
        }

        CompletionStage<Integer> idStage = data.banId != null
                ? CompletableFuture.completedFuture(data.banId)
                : MongoAsync.first(reactiveCounters.findOneAndUpdate(
                        new Document("_id", "ban_id"), new Document("$inc", new Document("seq", 1)),
                        new FindOneAndUpdateOptions().upsert(true).returnDocument(ReturnDocument.AFTER)))
                        .thenApply(BanDataRepository::counterValue);
        return idStage.thenCompose(banId -> {
            data.banId = banId;
            CompletionStage<Document> playerStage = !PlayerPids.isAssigned(data.pid) && data.uuid != null && !data.uuid.isBlank()
                    ? MongoAsync.first(reactivePlayers.find(eq("uuid", data.uuid)).projection(new Document("pid", 1)))
                    : CompletableFuture.completedFuture(null);
            return playerStage.thenCompose(player -> {
                if (player != null) data.pid = PlayerPids.orNull(player.getInteger("pid"));
                return MongoAsync.first(reactiveCollection.replaceOne(filter, data, new ReplaceOptions().upsert(true)))
                        .thenApply(res -> true);
            });
        });
    }

    public boolean delete(String uuid, String ip) {
        var filter = identifierFilter(uuid, ip);
        if (filter == null) {
            return false;
        }
        return collection.deleteMany(filter).getDeletedCount() > 0;
    }

    /**
     * The ban of this account or address that holds now, or null. {@link #find} returns any row that
     * matches, so there an expired ban can hide the one that holds.
     */
    public BanData findActive(String uuid, String ip) {
        var filter = identifierFilter(uuid, ip);
        if (filter == null) {
            return null;
        }
        return collection.find(and(filter, or(eq("expire_date", null), gt("expire_date", Instant.now())))).first();
    }

    /** Deletes the bans of this account or address that have expired by now, and no other, however new it is. */
    public void deleteExpired(String uuid, String ip) {
        var filter = identifierFilter(uuid, ip);
        if (filter == null || isReadOnly()) {
            return;
        }
        collection.deleteMany(and(filter, lte("expire_date", Instant.now())));
    }

    /**
     * Takes the IP off one ban; its UUID stays banned and other bans are not touched. The IP and
     * the UUID are matched too, so a ban changed since it was read is left alone and the last
     * identifier of a ban is never cleared.
     */
    public boolean releaseIp(int banId, String ip, String uuid) {
        if (ip == null || uuid == null || uuid.isBlank() || isReadOnly()) {
            return false;
        }
        return collection.updateOne(and(eq("ban_id", banId), eq("ip", ip), eq("uuid", uuid)), set("ip", null))
                .getModifiedCount() > 0;
    }

    /** The numbers of the bans other than {@code banId} that still hold {@code ip} and have not expired. */
    public List<Integer> activeBanIdsWithIp(String ip, int banId) {
        List<Integer> ids = new ArrayList<>();
        if (ip == null || ip.isBlank()) {
            return ids;
        }
        collection.find(and(eq("ip", ip), ne("ban_id", banId),
                        or(eq("expire_date", null), gt("expire_date", Instant.now()))))
                .forEach(ban -> ids.add(ban.banId));
        return ids;
    }

    /** Whether a ban that has not expired holds {@code ip} for somebody other than {@code uuid}. Blocking. */
    public boolean isIpBannedForAnother(String ip, String uuid) {
        return collection.find(and(eq("ip", ip), ne("uuid", uuid),
                or(eq("expire_date", null), gt("expire_date", Instant.now())))).first() != null;
    }

    /** The bans of {@code uuids} that have not expired, by uuid. Blocking. */
    public List<BanData> activeOf(Collection<String> uuids) {
        if (uuids.isEmpty()) return List.of();
        return collection.find(and(in("uuid", uuids), or(eq("expire_date", null), gt("expire_date", Instant.now()))))
                .into(new ArrayList<>());
    }

    /** The bans among {@code banIds} that have not expired, in one read that gives up after {@code timeout}. */
    public List<BanData> activeByBanIds(Collection<Integer> banIds, Duration timeout) {
        if (banIds.isEmpty()) return List.of();
        return collection.withTimeout(timeout.toMillis(), TimeUnit.MILLISECONDS).find(and(in("ban_id", banIds), or(eq("expire_date", null), gt("expire_date", Instant.now()))))
                .into(new ArrayList<>());
    }

    /** The uuids under a ban that has not expired. Blocking; the alts sweep keeps their records. */
    public List<String> activeUuids() {
        List<String> uuids = new ArrayList<>();
        collection.withDocumentClass(Document.class)
                .find(or(eq("expire_date", null), gt("expire_date", Instant.now())))
                .projection(new Document("uuid", 1))
                .forEach(doc -> {
                    String uuid = doc.getString("uuid");
                    if (uuid != null && !uuid.isBlank()) uuids.add(uuid);
                });
        return uuids;
    }

    public CompletionStage<Boolean> deleteAsync(String uuid, String ip) {
        var filter = identifierFilter(uuid, ip);
        if (filter == null) {
            return CompletableFuture.completedFuture(false);
        }
        return MongoAsync.first(reactiveCollection.deleteMany(filter))
                .thenApply(res -> res != null && res.getDeletedCount() > 0);
    }

    public PagedDataResult<BanData> search(String value, int limit, int page) {
        return MongoUtils.search(collection, "name", value, limit, page);
    }

    public List<BanData> findAll() {
        return collection.find().into(new ArrayList<>());
    }

    private static Bson identifierFilter(String uuid, String ip) {
        if (uuid != null && ip != null) {
            return or(eq("uuid", uuid), eq("ip", ip));
        }
        if (uuid != null) {
            return eq("uuid", uuid);
        }
        if (ip != null) {
            return eq("ip", ip);
        }
        return null;
    }
}
