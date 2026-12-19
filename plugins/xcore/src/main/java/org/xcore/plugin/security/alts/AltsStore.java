package org.xcore.plugin.security.alts;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.FindOneAndUpdateOptions;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.ReplaceOptions;
import com.mongodb.client.model.ReturnDocument;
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
import static com.mongodb.client.model.Filters.ne;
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
        return marksOf(marks, uuid);
    }

    private static Map<String, AltMark.Kind> marksOf(MongoCollection<Document> marks, String uuid) {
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
        if (readOnly) throw new IllegalStateException("The database is read-only");
        return marks.deleteOne(eq("_id", AltMark.id(first, second))).getDeletedCount() > 0;
    }

    // --- flags

    /**
     * Stores a finding in one atomic step: the stored action only ever goes up, whichever server
     * writes last. {@link Saved#news()} is a new flag, or one whose action went up; only news is
     * announced, so the same finding on every rejoin tells staff once. A pair staff dismissed
     * meanwhile is not flagged again.
     *
     * <p>A notify or deny flag owes an audit note, and stays {@code audited: false} until
     * {@link #markAudited} records it. {@link Saved#auditOwed()} is set on news, and on a later
     * finding of the same action while the note is still missing, so a note lost to a failure is
     * written on the next join.
     */
    public Saved saveFlag(String uuid, Finding finding, String server, Instant at) {
        if (readOnly) return Saved.NONE;
        if (dismissed(uuid, finding.bannedUuid())) return Saved.NONE;
        int rank = rank(finding.action());
        Document raised = new Document("$lt", List.of(new Document("$ifNull", List.of("$action_rank", 0)), rank));
        Document set = new Document()
                .append("uuid", keep("uuid", uuid))
                .append("ban_id", keep("ban_id", finding.banId()))
                .append("first_at", keep("first_at", Date.from(at)))
                .append("banned_uuid", literal(finding.bannedUuid()))
                .append("rule", literal(finding.rule().key))
                .append("signals", literal(finding.signals()))
                .append("server", literal(server))
                .append("last_at", literal(Date.from(at)))
                .append("expires_at", literal(Date.from(at.plus(FLAG_RETENTION))))
                .append("hits", new Document("$add", List.of(new Document("$ifNull", List.of("$hits", 0)), 1)))
                .append("action_rank", new Document("$max", List.of(new Document("$ifNull", List.of("$action_rank", 0)), rank)))
                .append("audited", new Document("$cond", List.of(raised, finding.action() == Action.WATCH,
                        new Document("$ifNull", List.of("$audited", true)))));
        List<Document> branches = new ArrayList<>();
        for (Action action : Action.values()) {
            branches.add(new Document("case", new Document("$eq", List.of("$action_rank", rank(action))))
                    .append("then", action.key));
        }
        Document actionFromRank = new Document("action",
                new Document("$switch", new Document("branches", branches).append("default", Action.WATCH.key)));
        Document before = flags.findOneAndUpdate(eq("_id", uuid + "|" + finding.banId()),
                List.of(new Document("$set", set), new Document("$set", actionFromRank)),
                new FindOneAndUpdateOptions().upsert(true).returnDocument(ReturnDocument.BEFORE));
        // A dismissal written between the check above and this write would miss the flag: mark()
        // writes the mark before it deletes the pair's flags, so looking again closes the gap.
        if (dismissed(uuid, finding.bannedUuid())) {
            flags.deleteOne(eq("_id", uuid + "|" + finding.banId()));
            return Saved.NONE;
        }
        boolean owes = finding.action() != Action.WATCH;
        Number previous = before == null ? null : before.get("action_rank", Number.class);
        if (previous == null || previous.intValue() < rank) return new Saved(true, owes);
        return new Saved(false, owes && previous.intValue() == rank && Boolean.FALSE.equals(before.getBoolean("audited")));
    }

    /**
     * Records that the audit note of a flag is stored. Only a flag still at {@code action} is
     * marked: one raised meanwhile owes a note of its own.
     */
    public void markAudited(String uuid, int banId, Action action) {
        if (readOnly) return;
        flags.updateOne(and(eq("_id", uuid + "|" + banId), eq("action_rank", rank(action))),
                new Document("$set", new Document("audited", true)));
    }

    /** What {@link #saveFlag} did. */
    public record Saved(boolean news, boolean auditOwed) {
        public static final Saved NONE = new Saved(false, false);
    }

    private boolean dismissed(String first, String second) {
        Document mark = marks.find(eq("_id", AltMark.id(first, second))).first();
        return mark != null && AltMark.Kind.parse(mark.getString("kind")) == AltMark.Kind.DISMISSED;
    }

    private static int rank(Action action) {
        return action.ordinal() + 1;
    }

    private static Document keep(String field, Object value) {
        return new Document("$ifNull", List.of("$" + field, literal(value)));
    }

    private static Document literal(Object value) {
        return new Document("$literal", value);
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

    /**
     * Writes the lookup log entry before the result is shown. A read-only database cannot keep
     * the log, so the lookup is refused rather than left off the record.
     */
    public void logLookup(Lookup lookup) {
        if (readOnly) throw new IllegalStateException("The database is read-only: lookups are not logged");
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

    /**
     * Deny flags of one account, less those on a pair staff dismissed: a dismissal that raced a
     * join cannot keep the account out. A flag whose audit note is not stored yet acts on no one:
     * the account joins, and the join writes the note before the flag can deny it.
     */
    public List<Flag> denyFlagsOf(String uuid) {
        return denyFlags(flags, marks, uuid);
    }

    /** {@link #denyFlagsOf(String)} for the handshake: each read gives up after {@code timeout}. */
    public List<Flag> denyFlagsOf(String uuid, Duration timeout) {
        long millis = timeout.toMillis();
        return denyFlags(flags.withTimeout(millis, TimeUnit.MILLISECONDS),
                marks.withTimeout(millis, TimeUnit.MILLISECONDS), uuid);
    }

    private static List<Flag> denyFlags(MongoCollection<Document> flags, MongoCollection<Document> marks, String uuid) {
        List<Flag> found = new ArrayList<>();
        flags.find(and(eq("uuid", uuid), eq("action", Action.DENY.key), ne("audited", false))).forEach(doc -> {
            Flag flag = Flag.from(doc);
            if (flag != null) found.add(flag);
        });
        if (found.isEmpty()) return found;
        Map<String, AltMark.Kind> staff = marksOf(marks, uuid);
        found.removeIf(flag -> staff.get(flag.bannedUuid()) == AltMark.Kind.DISMISSED);
        return found;
    }
}
