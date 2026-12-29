package org.xcore.plugin.security.alts;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Accumulators;
import com.mongodb.client.model.Aggregates;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.Sorts;
import com.mongodb.client.model.UpdateOptions;
import com.mongodb.client.model.Updates;
import jakarta.inject.Singleton;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.xcore.plugin.config.TomlSecretsConfig;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static com.mongodb.client.model.Filters.and;
import static com.mongodb.client.model.Filters.eq;
import static com.mongodb.client.model.Filters.gte;
import static com.mongodb.client.model.Filters.in;
import static com.mongodb.client.model.Filters.lt;
import static com.mongodb.client.model.Filters.ne;
import static com.mongodb.client.model.Filters.nin;
import static com.mongodb.client.model.Filters.or;

/**
 * {@code player_connections}: one document per account, server, device and address, written at
 * join. Blocking: call it from the storage executor, an ingress worker or a transport thread,
 * never from the game thread.
 */
@Singleton
public class ConnectionRepository {
    public static final String COLLECTION = "player_connections";
    /** Most documents one account keeps; an evader rotating addresses evicts their own oldest. */
    static final int MAX_PER_ACCOUNT = 50;
    /** Most documents one lookup reads. */
    static final int MAX_CANDIDATES = 500;
    /** No document lives longer than this after it was last seen, ban or not. */
    static final Duration HARD_LIMIT = Duration.ofDays(365);

    private final MongoCollection<Document> collection;
    private final boolean readOnly;

    public ConnectionRepository(MongoDatabase database, TomlSecretsConfig secrets) {
        this.collection = database.getCollection(COLLECTION);
        this.readOnly = secrets.database != null && secrets.database.readOnly;
        if (!readOnly) {
            collection.createIndex(new Document("uuid", 1).append("last_seen", -1));
            collection.createIndex(new Document("server", 1).append("device", 1));
            collection.createIndex(new Document("ip", 1).append("last_seen", -1));
            collection.createIndex(new Document("net", 1).append("last_seen", -1));
            collection.createIndex(new Document("expires_at", 1), new IndexOptions().expireAfter(0L, TimeUnit.SECONDS));
        }
    }

    /** Adds one sighting. Returns whether it opened a new document. */
    public boolean record(Sighting sighting, IdentityKeys.Keys keys) {
        if (readOnly) return false;
        Instant at = sighting.at();
        // Written down now, because the sweep and the trim may later drop the older records.
        boolean origin = collection.find(eq("uuid", sighting.uuid())).projection(new Document("_id", 1)).first() == null;
        List<Bson> updates = new ArrayList<>(List.of(
                Updates.setOnInsert("uuid", sighting.uuid()),
                Updates.setOnInsert("server", sighting.server()),
                Updates.min("first_seen", Date.from(at)),
                Updates.max("last_seen", Date.from(at)),
                Updates.max("expires_at", Date.from(at.plus(HARD_LIMIT))),
                Updates.set("name", sighting.name()),
                Updates.set("via", sighting.via().key),
                Updates.inc("count", 1)));
        if (origin) updates.add(Updates.setOnInsert("origin", true));
        if (keys.device() != null) updates.add(Updates.setOnInsert("device", keys.device()));
        if (keys.ip() != null) updates.add(Updates.setOnInsert("ip", keys.ip()));
        if (keys.net() != null) updates.add(Updates.setOnInsert("net", keys.net()));
        if (!sighting.copresent().isEmpty()) {
            updates.add(Updates.addEachToSet("copresent", List.copyOf(sighting.copresent())));
        }
        var result = collection.updateOne(eq("_id", id(sighting, keys)), Updates.combine(updates), new UpdateOptions().upsert(true));
        boolean inserted = result.getUpsertedId() != null;
        if (inserted) trim(sighting.uuid());
        return inserted;
    }

    /**
     * Takes the one notice that staff get about the place of {@code sighting}. Returns whether it
     * was still to be given.
     */
    public boolean takeNotice(Sighting sighting, IdentityKeys.Keys keys) {
        if (readOnly) return false;
        return collection.updateOne(and(eq("_id", id(sighting, keys)), ne("noticed", true)),
                Updates.set("noticed", true)).getModifiedCount() > 0;
    }

    private static String id(Sighting sighting, IdentityKeys.Keys keys) {
        return String.join("|", sighting.uuid(), sighting.server(),
                keys.device() == null ? "-" : keys.device(), keys.ip() == null ? "-" : keys.ip());
    }

    /**
     * Keeps the newest {@link #MAX_PER_ACCOUNT} documents of an account. A document another
     * server refreshed after it was picked is not deleted; the trim then looks again.
     */
    void trim(String uuid) {
        for (int attempt = 0; attempt < 3; attempt++) {
            List<Bson> extra = new ArrayList<>();
            collection.find(eq("uuid", uuid)).sort(Sorts.descending("last_seen")).skip(MAX_PER_ACCOUNT)
                    .projection(new Document("_id", 1).append("last_seen", 1))
                    .forEach(doc -> extra.add(and(eq("_id", doc.get("_id")), eq("last_seen", doc.get("last_seen")))));
            if (extra.isEmpty()) return;
            if (collection.deleteMany(or(extra)).getDeletedCount() == extra.size()) return;
        }
    }

    public List<ConnectionRecord> ofAccount(String uuid) {
        List<ConnectionRecord> records = new ArrayList<>();
        collection.find(eq("uuid", uuid)).sort(Sorts.descending("last_seen")).limit(MAX_PER_ACCOUNT)
                .forEach(doc -> records.add(ConnectionRecord.from(doc)));
        return records;
    }

    /** Accounts seen on one address key, newest first. */
    public List<ConnectionRecord> onIp(String ipKey) {
        List<ConnectionRecord> records = new ArrayList<>();
        collection.find(eq("ip", ipKey)).sort(Sorts.descending("last_seen")).limit(MAX_CANDIDATES)
                .forEach(doc -> records.add(ConnectionRecord.from(doc)));
        return records;
    }

    /**
     * Other accounts' documents that share a device, address or network with {@code own}, newest
     * first. Each kind is read on its own, so a crowded subnet cannot push a device match out.
     */
    public Candidates candidates(String subject, Collection<ConnectionRecord> own) {
        List<Bson> devices = new ArrayList<>();
        Set<String> ips = new HashSet<>();
        Set<String> nets = new HashSet<>();
        for (ConnectionRecord record : own) {
            if (record.device() != null) devices.add(and(eq("server", record.server()), eq("device", record.device())));
            if (record.ip() != null) ips.add(record.ip());
            if (record.net() != null) nets.add(record.net());
        }
        Map<String, ConnectionRecord> found = new LinkedHashMap<>();
        boolean truncated = false;
        if (!devices.isEmpty()) truncated |= read(and(ne("uuid", subject), or(devices)), MAX_CANDIDATES / 4, found);
        if (!ips.isEmpty()) truncated |= read(and(ne("uuid", subject), in("ip", ips)), MAX_CANDIDATES / 2, found);
        if (!nets.isEmpty()) truncated |= read(and(ne("uuid", subject), in("net", nets)), MAX_CANDIDATES / 4, found);
        return new Candidates(List.copyOf(found.values()), truncated);
    }

    /**
     * How many accounts used each of the subject's ip and net keys since {@code since}, counted
     * over the whole collection so no read limit can make a crowded address look quiet.
     */
    public Map<String, Integer> crowd(Collection<ConnectionRecord> own, Instant since) {
        Set<String> ips = new HashSet<>();
        Set<String> nets = new HashSet<>();
        for (ConnectionRecord record : own) {
            if (record.ip() != null) ips.add(record.ip());
            if (record.net() != null) nets.add(record.net());
        }
        Map<String, Integer> counts = new HashMap<>();
        countAccounts("ip", ips, since, counts);
        countAccounts("net", nets, since, counts);
        return counts;
    }

    private void countAccounts(String field, Set<String> keys, Instant since, Map<String, Integer> into) {
        if (keys.isEmpty()) return;
        collection.aggregate(List.of(
                Aggregates.match(and(in(field, keys), gte("last_seen", Date.from(since)))),
                Aggregates.group(new Document("key", "$" + field).append("uuid", "$uuid")),
                Aggregates.group("$_id.key", Accumulators.sum("accounts", 1))
        )).forEach(doc -> into.put(doc.getString("_id"), doc.get("accounts", Number.class).intValue()));
    }

    /**
     * Other accounts' documents on the subject's addresses that list the subject as online with
     * them. Read apart from {@link #candidates}, so no read limit can hide that two accounts are
     * a household.
     */
    public List<ConnectionRecord> copresentWith(String subject, Collection<ConnectionRecord> own) {
        Set<String> ips = new HashSet<>();
        for (ConnectionRecord record : own) {
            if (record.ip() != null) ips.add(record.ip());
        }
        List<ConnectionRecord> records = new ArrayList<>();
        if (ips.isEmpty()) return records;
        collection.find(and(in("ip", ips), eq("copresent", subject), ne("uuid", subject)))
                .limit(MAX_CANDIDATES).forEach(doc -> records.add(ConnectionRecord.from(doc)));
        return records;
    }

    private boolean read(Bson filter, int limit, Map<String, ConnectionRecord> into) {
        int[] seen = {0};
        collection.find(filter).sort(Sorts.descending("last_seen")).limit(limit + 1).forEach(doc -> {
            if (++seen[0] > limit) return;
            into.putIfAbsent(doc.get("_id").toString(), ConnectionRecord.from(doc));
        });
        return seen[0] > limit;
    }

    /**
     * Deletes documents not seen for {@code retention}, except those of {@code held} accounts
     * (under a ban, or flagged as evading one). Returns how many went.
     */
    public long sweep(Duration retention, Collection<String> held, Instant now) {
        if (readOnly) return 0;
        Bson stale = lt("last_seen", Date.from(now.minus(retention)));
        Bson filter = held.isEmpty() ? stale : and(stale, nin("uuid", held));
        return collection.deleteMany(filter).getDeletedCount();
    }

    /** Documents seen since {@code since}, for {@code alts-report}. */
    public List<ConnectionRecord> seenSince(Instant since, int limit) {
        List<ConnectionRecord> records = new ArrayList<>();
        collection.find(gte("last_seen", Date.from(since))).limit(limit)
                .forEach(doc -> records.add(ConnectionRecord.from(doc)));
        return records;
    }

    public long count() {
        return collection.estimatedDocumentCount();
    }

    public record Candidates(List<ConnectionRecord> records, boolean truncated) {
        public Candidates {
            records = List.copyOf(records);
        }
    }
}
