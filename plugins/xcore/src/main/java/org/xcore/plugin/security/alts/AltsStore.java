package org.xcore.plugin.security.alts;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.ReplaceOptions;
import com.mongodb.client.model.UpdateOptions;
import com.mongodb.client.model.Updates;
import jakarta.inject.Singleton;
import org.bson.Document;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.security.alts.EvasionPolicy.Action;
import org.xcore.plugin.security.alts.EvasionPolicy.Finding;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static com.mongodb.client.model.Filters.and;
import static com.mongodb.client.model.Filters.eq;
import static com.mongodb.client.model.Filters.gte;
import static com.mongodb.client.model.Filters.or;

/**
 * The ledger's own small collections, all written by the plugin alone:
 * <ul>
 *   <li>{@code alt_marks}: staff's "not an alt" or "same person" on a pair;</li>
 *   <li>{@code evasion_flags}: an account that joined looking like a banned one, per ban;</li>
 *   <li>{@code alt_lookups}: who looked whose links up, and from where.</li>
 * </ul>
 * Blocking; never on the game thread.
 */
@Singleton
public class AltsStore {
    public static final String MARKS = "alt_marks";
    public static final String FLAGS = "evasion_flags";
    public static final String LOOKUPS = "alt_lookups";
    static final Duration FLAG_RETENTION = Duration.ofDays(180);
    static final Duration LOOKUP_RETENTION = Duration.ofDays(400);

    private final MongoCollection<Document> marks;
    private final MongoCollection<Document> flags;
    private final MongoCollection<Document> lookups;
    private final boolean readOnly;

    public AltsStore(MongoDatabase database, TomlSecretsConfig secrets) {
        this.marks = database.getCollection(MARKS);
        this.flags = database.getCollection(FLAGS);
        this.lookups = database.getCollection(LOOKUPS);
        this.readOnly = secrets.database != null && secrets.database.readOnly;
        if (!readOnly) {
            marks.createIndex(new Document("a", 1));
            marks.createIndex(new Document("b", 1));
            flags.createIndex(new Document("uuid", 1));
            flags.createIndex(new Document("banned_uuid", 1));
            flags.createIndex(new Document("expires_at", 1), new IndexOptions().expireAfter(0L, TimeUnit.SECONDS));
            lookups.createIndex(new Document("at", -1));
            lookups.createIndex(new Document("target_uuid", 1).append("at", -1));
            lookups.createIndex(new Document("expires_at", 1), new IndexOptions().expireAfter(0L, TimeUnit.SECONDS));
        }
    }

    // --- marks

    /** Staff marks of pairs that include {@code uuid}, by the other account. */
    public Map<String, AltMark.Kind> marksOf(String uuid) {
        Map<String, AltMark.Kind> result = new HashMap<>();
        marks.find(or(eq("a", uuid), eq("b", uuid))).forEach(doc -> {
            AltMark.Kind kind = AltMark.Kind.parse(doc.getString("kind"));
            if (kind == null) return;
            String other = uuid.equals(doc.getString("a")) ? doc.getString("b") : doc.getString("a");
            result.put(other, kind);
        });
        return result;
    }

    /**
     * Records staff's word on a pair. Dismissing also drops the join flags between the two, so a
     * kept-out account can join again.
     */
    public void mark(String first, String second, AltMark.Kind kind, String actor, String reason, Instant at) {
        if (readOnly) throw new IllegalStateException("The database is read-only");
        String low = first.compareTo(second) <= 0 ? first : second;
        String high = low.equals(first) ? second : first;
        marks.replaceOne(eq("_id", AltMark.id(first, second)), new Document("_id", AltMark.id(first, second))
                        .append("a", low).append("b", high).append("kind", kind.key)
                        .append("actor", actor).append("reason", reason == null ? "" : reason).append("at", Date.from(at)),
                new ReplaceOptions().upsert(true));
        if (kind == AltMark.Kind.DISMISSED) {
            flags.deleteMany(or(and(eq("uuid", first), eq("banned_uuid", second)),
                    and(eq("uuid", second), eq("banned_uuid", first))));
        }
    }

    /** Takes staff's mark off a pair. Returns whether there was one. */
    public boolean unmark(String first, String second) {
        if (readOnly) return false;
        return marks.deleteOne(eq("_id", AltMark.id(first, second))).getDeletedCount() > 0;
    }

    // --- flags

    /** The join flags of one account, by ban number. */
    public Map<Integer, Flag> flagsOf(String uuid) {
        Map<Integer, Flag> result = new HashMap<>();
        flags.find(eq("uuid", uuid)).forEach(doc -> {
            Flag flag = Flag.from(doc);
            if (flag != null) result.put(flag.banId(), flag);
        });
        return result;
    }

    /**
     * Stores a finding. Returns whether it is news: a new flag, or one whose action went up.
     * Only news is announced, so the same finding on every rejoin tells staff once.
     */
    public boolean saveFlag(String uuid, Finding finding, String server, Instant at, @Nullable Flag previous) {
        if (readOnly) return false;
        Action action = previous != null && previous.action().compareTo(finding.action()) > 0
                ? previous.action() : finding.action();
        flags.updateOne(eq("_id", uuid + "|" + finding.banId()), Updates.combine(
                Updates.setOnInsert("uuid", uuid),
                Updates.setOnInsert("ban_id", finding.banId()),
                Updates.setOnInsert("first_at", Date.from(at)),
                Updates.set("banned_uuid", finding.bannedUuid()),
                Updates.set("rule", finding.rule().key),
                Updates.set("action", action.key),
                Updates.set("signals", finding.signals()),
                Updates.set("server", server),
                Updates.set("last_at", Date.from(at)),
                Updates.set("expires_at", Date.from(at.plus(FLAG_RETENTION))),
                Updates.inc("hits", 1)), new UpdateOptions().upsert(true));
        return previous == null || finding.action().compareTo(previous.action()) > 0;
    }

    /** The accounts {@code uuid} shares a join flag with, on either side. */
    public Set<String> flagPartners(String uuid) {
        Set<String> result = new HashSet<>();
        flags.find(or(eq("uuid", uuid), eq("banned_uuid", uuid)))
                .projection(new Document("uuid", 1).append("banned_uuid", 1))
                .forEach(doc -> {
                    String other = uuid.equals(doc.getString("uuid")) ? doc.getString("banned_uuid") : doc.getString("uuid");
                    if (other != null) result.add(other);
                });
        return result;
    }

    /** Accounts with a flag: the sweep keeps their records while the flag lives. */
    public List<String> flaggedAccounts() {
        List<String> result = new ArrayList<>();
        flags.find().projection(new Document("uuid", 1))
                .forEach(doc -> result.add(doc.getString("uuid")));
        return result;
    }

    /** Flags raised since {@code since}, for {@code alts-report}. */
    public List<Flag> flagsSince(Instant since) {
        List<Flag> result = new ArrayList<>();
        flags.find(gte("first_at", Date.from(since))).forEach(doc -> {
            Flag flag = Flag.from(doc);
            if (flag != null) result.add(flag);
        });
        return result;
    }

    /** Marks made since {@code since}, for {@code alts-report}. */
    public List<AltMark> marksSince(Instant since) {
        List<AltMark> result = new ArrayList<>();
        marks.find(gte("at", Date.from(since))).forEach(doc -> {
            AltMark.Kind kind = AltMark.Kind.parse(doc.getString("kind"));
            Date at = doc.getDate("at");
            if (kind != null) result.add(new AltMark(doc.getString("a"), doc.getString("b"), kind,
                    doc.getString("actor"), doc.getString("reason"), at == null ? Instant.EPOCH : at.toInstant()));
        });
        return result;
    }

    // --- lookups

    /** Writes the lookup log entry before the result is shown. */
    public void logLookup(Lookup lookup) {
        if (readOnly) return;
        Document actor = new Document("type", lookup.actorType()).append("name", lookup.actorName());
        if (lookup.actorDiscordId() != null) actor.append("discord_id", lookup.actorDiscordId());
        Document doc = new Document("at", Date.from(lookup.at()))
                .append("actor", actor)
                .append("channel", lookup.channel())
                .append("server", lookup.server())
                .append("target_uuid", lookup.targetUuid())
                .append("results", lookup.results())
                .append("expires_at", Date.from(lookup.at().plus(LOOKUP_RETENTION)));
        if (lookup.targetPid() != null) doc.append("target_pid", lookup.targetPid());
        if (lookup.caseNumber() != null) doc.append("case_number", lookup.caseNumber());
        lookups.insertOne(doc);
    }

    /** The latest lookups, newest first, for {@code alts log}. */
    public List<Document> recentLookups(int limit, @Nullable String targetUuid) {
        List<Document> result = new ArrayList<>();
        var query = targetUuid == null ? lookups.find() : lookups.find(eq("target_uuid", targetUuid));
        query.sort(new Document("at", -1)).limit(limit).forEach(result::add);
        return result;
    }

    /** Lookup log entry. {@code channel} is {@code console}, {@code game} or {@code discord}. */
    public record Lookup(Instant at, String actorType, String actorName, @Nullable String actorDiscordId,
                         String channel, String server, String targetUuid, @Nullable Integer targetPid,
                         @Nullable Integer caseNumber, int results) {
    }

    /** One stored join flag. */
    public record Flag(String uuid, int banId, String bannedUuid, String rule, Action action,
                       Instant firstAt, Instant lastAt, int hits) {
        static @Nullable Flag from(Document doc) {
            Number banId = doc.get("ban_id", Number.class);
            Action action = Action.parse(doc.getString("action"));
            if (banId == null || action == null) return null;
            Date first = doc.getDate("first_at");
            Date last = doc.getDate("last_at");
            Number hits = doc.get("hits", Number.class);
            return new Flag(doc.getString("uuid"), banId.intValue(), doc.getString("banned_uuid"),
                    doc.getString("rule"), action,
                    first == null ? Instant.EPOCH : first.toInstant(), last == null ? Instant.EPOCH : last.toInstant(),
                    hits == null ? 1 : hits.intValue());
        }
    }

    /** Deny flags of one account, for the handshake check. */
    public List<Flag> denyFlagsOf(String uuid) {
        List<Flag> result = new ArrayList<>();
        flags.find(and(eq("uuid", uuid), eq("action", Action.DENY.key))).forEach(doc -> {
            Flag flag = Flag.from(doc);
            if (flag != null) result.add(flag);
        });
        return result;
    }
}
