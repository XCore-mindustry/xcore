package org.xcore.plugin.database.repository;

import arc.util.Strings;
import com.mongodb.MongoWriteException;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.FindOneAndUpdateOptions;
import com.mongodb.client.model.Projections;
import com.mongodb.client.model.ReturnDocument;
import com.mongodb.client.model.UpdateOptions;
import com.mongodb.client.model.Updates;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.bson.Document;
import org.bson.RawBsonDocument;
import org.bson.types.ObjectId;
import org.xcore.plugin.common.PLog;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.database.MongoAsync;
import org.xcore.plugin.database.ReactiveMongoStore;
import org.xcore.plugin.model.MapData;

import java.util.Optional;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.regex.Pattern;

import static com.mongodb.client.model.Filters.*;

@Singleton
public class MapDataRepository extends DataRepository<MapData> {
    /** Held by {@link #findOrCreate} while it looks a map up and creates its record. */
    private final Object creationLock = new Object();


    /**
     * The custom map files the engine loaded, as of its last reload; {@code null} until the
     * first one. Kept in memory so that lookups running on database driver threads do not
     * touch the disk.
     */
    private volatile java.util.Set<String> installedCustomMaps;

    @Inject
    public MapDataRepository(MongoDatabase database, ReactiveMongoStore reactiveMongoStore, TomlSecretsConfig secretsConfig) {
        super(database, reactiveMongoStore, "maps", MapData.class, secretsConfig);

        collection.createIndex(new Document("name", -1));
        collection.createIndex(new Document("author", -1));
        collection.createIndex(new Document("file_name", -1));
        collection.createIndex(new Document("game_mode", -1));
        collection.createIndex(new Document("popularity", -1));
        collection.createIndex(new Document("reputation", -1));
        collection.createIndex(new Document("interest", -1));
        collection.createIndex(new Document("played_times_year", 1));
    }

    /** Called on the game thread after every map reload with the custom map files loaded. */
    public void installedCustomMaps(java.util.Collection<String> fileNames) {
        this.installedCustomMaps = java.util.Set.copyOf(fileNames);
    }

    /**
     * Whether a map file is installed on this server. A record stored under one file name
     * belongs to that file while it is installed: another file with the same map name and
     * author does not share its statistics (map-updates-design-spec.md, stage 3).
     */
    boolean customMapInstalled(String fileName) {
        if (fileName == null || fileName.isBlank()) return false;
        var loaded = installedCustomMaps;
        if (loaded != null) return loaded.contains(fileName);
        // Before the engine's first load: look at the folder itself.
        return fileOnDisk(fileName);
    }

    static boolean fileOnDisk(String fileName) {
        var directory = mindustry.Vars.customMapDirectory;
        return directory != null && fileName != null && !fileName.isBlank()
                && !fileName.contains("/") && !fileName.contains("\\") && directory.child(fileName).exists();
    }

    /**
     * Whether {@code record}, found by map name and author, may serve {@code fileName}: not when
     * it is stored under another file that is still installed. Records without a file name
     * (legacy, or {@code "Unknown"}) and records of renamed or removed files stay usable.
     */
    static boolean aliasAllowed(MapData record, String fileName, Predicate<String> installed) {
        return record != null && aliasAllowed(record.fileName, fileName, installed);
    }

    /** {@link #aliasAllowed(MapData, String, Predicate)} for a record stored under {@code owner}. */
    static boolean aliasAllowed(String owner, String fileName, Predicate<String> installed) {
        if (owner == null || owner.isBlank() || "Unknown".equals(owner)) return true;
        if (fileName != null && owner.equalsIgnoreCase(fileName)) return true;
        return !installed.test(owner);
    }

    /** The records found by name and author that {@code fileName} may use. */
    static List<MapData> usableAliases(List<MapData> records, String fileName, Predicate<String> installed) {
        var usable = new ArrayList<MapData>(records.size());
        for (MapData record : records) {
            if (aliasAllowed(record, fileName, installed)) usable.add(record);
        }
        return usable;
    }

    /**
     * The statistics of an installed file from records already read: its own file name first,
     * then a record with the same map name and author that no other installed file owns.
     */
    public static MapData resolve(List<MapData> records, String fileName, String name, String author,
                                  String gameMode, Predicate<String> installed) {
        if (records == null || gameMode == null) return null;
        for (MapData record : records) {
            if (fileName != null && fileName.equals(record.fileName) && gameMode.equals(record.gameMode)) return record;
        }
        for (MapData record : records) {
            if (name != null && name.equals(record.name) && author != null && author.equals(record.author)
                    && gameMode.equals(record.gameMode) && aliasAllowed(record, fileName, installed)) {
                return record;
            }
        }
        return null;
    }

    /**
     * The record with this map name and author that {@code fileName} may use, when nothing is
     * stored under its own name. Exact names first, then a unique case-insensitive match.
     */
    public Optional<MapData> find(String name, String author, String gameMode, String fileName) {
        if (name == null || author == null || gameMode == null) {
            return Optional.empty();
        }
        var exact = usableAliases(collection.find(and(
                eq("name", name),
                eq("author", author),
                eq("game_mode", gameMode)
        )).limit(10).into(new ArrayList<>()), fileName, this::customMapInstalled);
        if (!exact.isEmpty()) return Optional.of(exact.getFirst());

        String plainName = Strings.stripColors(name);
        String plainAuthor = Strings.stripColors(author);
        var matches = usableAliases(collection.find(and(
                regex("name", "^" + Pattern.quote(plainName) + "$", "i"),
                regex("author", "^" + Pattern.quote(plainAuthor) + "$", "i"),
                regex("game_mode", "^" + Pattern.quote(gameMode) + "$", "i")
        )).limit(10).into(new ArrayList<>()), fileName, this::customMapInstalled);
        return matches.size() == 1 ? Optional.of(matches.getFirst()) : Optional.empty();
    }

    public Optional<MapData> find(String name, String author, String gameMode) {
        if (name == null || author == null || gameMode == null) {
            return Optional.empty();
        }

        MapData doc = collection.find(and(
                eq("name", name),
                eq("author", author),
                eq("game_mode", gameMode)
        )).first();

        if (doc == null) {
            String plainName = Strings.stripColors(name);
            String plainAuthor = Strings.stripColors(author);
            var matches = collection.find(and(
                    regex("name", "^" + Pattern.quote(plainName) + "$", "i"),
                    regex("author", "^" + Pattern.quote(plainAuthor) + "$", "i"),
                    regex("game_mode", "^" + Pattern.quote(gameMode) + "$", "i")
            )).limit(2).into(new java.util.ArrayList<>());
            doc = matches.size() == 1 ? matches.getFirst() : null;
        }

        return Optional.ofNullable(doc);
    }

    public Optional<MapData> findByFileName(String fileName, String gameMode) {
        if (fileName == null || fileName.isBlank() || gameMode == null || gameMode.isBlank()) {
            return Optional.empty();
        }

        MapData doc = collection.find(and(
                eq("file_name", fileName),
                eq("game_mode", gameMode)
        )).first();

        if (doc == null) {
            var matches = collection.find(and(
                    regex("file_name", "^" + Pattern.quote(fileName) + "$", "i"),
                    regex("game_mode", "^" + Pattern.quote(gameMode) + "$", "i")
            )).limit(2).into(new java.util.ArrayList<>());
            doc = matches.size() == 1 ? matches.getFirst() : null;
        }

        return Optional.ofNullable(doc);
    }

    /** An installed map file with the plain name and author the engine shows for it. */
    public record InstalledMap(String fileName, String name, String author) {
    }

    /**
     * The record of each of {@code maps} in {@code gameMode}, in the same order and {@code null}
     * where there is none: {@link #findByFileName(String, String)}, then
     * {@link #find(String, String, String, String)}, in two reads however many maps there are.
     * A record that cannot be decoded counts as missing and does not cost the other maps theirs.
     */
    public List<MapData> findInstalled(List<InstalledMap> maps, String gameMode) {
        if (maps.isEmpty()) return List.of();
        var index = new MapRecordIndex(database.getCollection("maps")
                .find(regex("game_mode", "^" + Pattern.quote(gameMode) + "$", "i"))
                .projection(Projections.include("name", "author", "file_name", "game_mode"))
                // The default first batch of 101 records would cost another round trip.
                .batchSize(10_000), gameMode);
        List<Object> ids = new ArrayList<>(maps.size());
        for (InstalledMap map : maps) ids.add(index.find(map, this::customMapInstalled));

        var wanted = ids.stream().filter(Objects::nonNull).distinct().toList();
        var records = new HashMap<Object, MapData>();
        if (!wanted.isEmpty()) {
            var codec = collection.getCodecRegistry().get(MapData.class);
            for (var raw : collection.withDocumentClass(RawBsonDocument.class)
                    .find(in("_id", wanted)).batchSize(wanted.size() + 1)) {
                try {
                    MapData record = raw.decode(codec);
                    records.put(record.id, record);
                } catch (RuntimeException unreadable) {
                    PLog.err("Map record @ cannot be read: @", raw.get("_id"), unreadable);
                }
            }
        }
        // Not List.of: a map without a record is a null entry.
        List<MapData> found = new ArrayList<>(maps.size());
        for (Object id : ids) found.add(records.get(id));
        return found;
    }

    public Optional<MapData> findByFileName(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return Optional.empty();
        }
        MapData doc = collection.find(eq("file_name", fileName)).first();
        if (doc == null) {
            var matches = collection.find(regex("file_name", "^" + Pattern.quote(fileName) + "$", "i"))
                    .limit(2).into(new java.util.ArrayList<>());
            doc = matches.size() == 1 ? matches.getFirst() : null;
        }
        return Optional.ofNullable(doc);
    }

    public List<MapData> findAll() {
        return collection.find().into(new ArrayList<>());
    }

    public java.util.concurrent.CompletionStage<List<MapData>> findAllAsync() {
        return MongoAsync.list(reactiveCollection.find());
    }

    /** Read-only compatibility lookup. Never creates or relinks identity from a filename/alias. */
    public java.util.concurrent.CompletionStage<MapData> findExistingAsync(
            String name, String fileName, String author, String gameMode) {
        if (fileName == null || fileName.isBlank() || gameMode == null || gameMode.isBlank()) {
            return java.util.concurrent.CompletableFuture.completedFuture(null);
        }
        String cleanName = name != null ? Strings.stripColors(name) : "";
        String cleanAuthor = author != null ? Strings.stripColors(author) : "";
        var fileFilter = and(eq("file_name", fileName), eq("game_mode", gameMode));
        return MongoAsync.list(reactiveCollection.find(fileFilter).limit(2)).thenCompose(exact -> {
            if (!exact.isEmpty()) {
                if (exact.size() == 1) return java.util.concurrent.CompletableFuture.completedFuture(exact.getFirst());
                var sorted = new java.util.ArrayList<>(exact);
                sorted.sort((a, b) -> Long.compare(b.playedTimes, a.playedTimes));
                return java.util.concurrent.CompletableFuture.completedFuture(sorted.getFirst());
            }
            // Legacy aliases may help read an existing record
            return MongoAsync.list(reactiveCollection.find(and(
                    regex("game_mode", "^" + Pattern.quote(gameMode) + "$", "i"),
                    or(regex("file_name", "^" + Pattern.quote(fileName) + "$", "i"),
                            and(regex("name", "^" + Pattern.quote(cleanName) + "$", "i"),
                                    regex("author", "^" + Pattern.quote(cleanAuthor) + "$", "i"))))).limit(10))
                    .thenCompose(found -> {
                        var matches = usableAliases(found, fileName, this::customMapInstalled);
                        if (!matches.isEmpty()) {
                            if (matches.size() == 1) return java.util.concurrent.CompletableFuture.completedFuture(matches.getFirst());
                            var sorted = new java.util.ArrayList<>(matches);
                            sorted.sort((a, b) -> Long.compare(b.playedTimes, a.playedTimes));
                            return java.util.concurrent.CompletableFuture.completedFuture(sorted.getFirst());
                        }
                        return java.util.concurrent.CompletableFuture.completedFuture(null);
                    });
        });
    }

    /**
     * The record of a map, created if there is none. Looking up and creating are two steps, and
     * the collection has no unique index on a map's identity, so callers on different storage
     * threads (a match starting, an RTV counting, the game-over menu) are serialized here: the
     * second finds the record the first created instead of inserting another.
     * <p>
     * One lock for every map, not one per name or file: a record is found by its file without
     * regard to case, or through an alias by name and author, and callers name a map without a
     * file differently, so no key computed from the arguments matches every way two calls can
     * reach the same record. The calls are few per round and quick.
     */
    public MapData findOrCreate(String name, String fileName, String author, String gameMode) {
        synchronized (creationLock) {
            MapData data = findByFileName(fileName, gameMode)
                    .or(() -> find(name, author, gameMode, fileName)).orElse(null);
            boolean created = data == null;
            if (created) data = new MapData(name, fileName, author, gameMode);
            if (created) save(data);
            return data;
        }
    }

    /** Add advisory metadata only; never overwrite an existing identity or unrelated statistics. */
    public java.util.concurrent.CompletionStage<Boolean> updateMapContentHashAsync(
            ObjectId id, String fileName, org.xcore.plugin.map.domain.MapContentHash hash) {
        if (id == null || fileName == null || hash == null || isReadOnly()) {
            return java.util.concurrent.CompletableFuture.completedFuture(false);
        }
        return MongoAsync.first(reactiveCollection.updateOne(
                and(eq("_id", id), eq("file_name", fileName), eq("content_hash", null)),
                Updates.set("content_hash", hash.asHex())))
                .thenApply(result -> result != null && result.getMatchedCount() > 0);
    }

    /** Write-behind vote persistence; shared state is already mutated on the tick thread. */
    public java.util.concurrent.CompletionStage<Boolean> applyVoteAsync(
            ObjectId id, int reputationDelta, double popularityDelta, int likeDelta, int dislikeDelta) {
        if (id == null || isReadOnly()) {
            return java.util.concurrent.CompletableFuture.completedFuture(false);
        }
        return MongoAsync.first(reactiveCollection.updateOne(
                eq("_id", id),
                Updates.combine(
                        Updates.inc("reputation", reputationDelta),
                        Updates.inc("popularity", popularityDelta),
                        Updates.inc("like", likeDelta),
                        Updates.inc("dislike", dislikeDelta),
                        Updates.set("updated_at", System.currentTimeMillis())
                ))).thenApply(result -> result != null && result.getMatchedCount() > 0);
    }

    public boolean markSkip(ObjectId id) {
        return updateById(id, Updates.combine(
                Updates.inc("popularity", -1.0),
                Updates.inc("interest", -0.5)
        ));
    }

    public boolean bumpPopularity(ObjectId id, double delta) {
        return updateById(id, Updates.inc("popularity", delta));
    }

    public boolean registerGameStats(ObjectId id,
                                     long duration,
                                     boolean isWin,
                                     String author,
                                     String mode,
                                     long playedTimes,
                                     long averageGameTime,
                                     long minimumGameTime,
                                     long maximumGameTime,
                                     int playedTimesYear,
                                     long lastPlayedTime,
                                     double popularity,
                                     double interest) {
        return updateById(id, Updates.combine(
                Updates.set("author", author),
                Updates.set("game_mode", mode),
                Updates.set("play_count", playedTimes),
                Updates.set("average_duration", averageGameTime),
                Updates.set("minimum_duration", minimumGameTime),
                Updates.set("maximum_duration", maximumGameTime),
                Updates.set("played_times_year", playedTimesYear),
                Updates.set("last_played_at", lastPlayedTime),
                Updates.set("popularity", popularity),
                Updates.set("interest", interest)
        ));
    }

    public void decayPopularity(double amount) {
        collection.updateMany(gt("popularity", 0), Updates.inc("popularity", -amount));
        collection.updateMany(lt("popularity", 0), Updates.set("popularity", 0.0));
    }

    public void decayInterest(double amount) {
        collection.updateMany(gt("interest", 0), Updates.inc("interest", -amount));
        collection.updateMany(lt("interest", 0), Updates.set("interest", 0.0));
    }

    public void checkMapDecay() {
        var counters = database.getCollection("counters");

        long now = System.currentTimeMillis();
        long dayMillis = 24 * 60 * 60 * 1000L;

        try {
            counters.updateOne(
                    eq("_id", "last_map_decay"),
                    Updates.setOnInsert("time", now),
                    new UpdateOptions().upsert(true)
            );
        } catch (MongoWriteException ignored) {
        }

        var claimed = counters.findOneAndUpdate(
                and(
                        eq("_id", "last_map_decay"),
                        lte("time", now - dayMillis)
                ),
                Updates.set("time", now),
                new FindOneAndUpdateOptions().returnDocument(ReturnDocument.BEFORE)
        );

        if (claimed != null) {
            PLog.info("Map popularity degradation started.");
            decayPopularity(0.1);
            decayInterest(0.1);
        }
    }

    private boolean updateById(ObjectId id, org.bson.conversions.Bson update) {
        if (id == null || update == null || isReadOnly()) {
            return false;
        }

        return collection.updateOne(
                eq("_id", id),
                Updates.combine(
                        update,
                        Updates.set("updated_at", System.currentTimeMillis())
                )
        ).getMatchedCount() > 0;
    }
}
