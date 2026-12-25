package org.xcore.plugin.database.repository;

import com.mongodb.ConnectionString;
import com.mongodb.MongoClientSettings;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;
import com.mongodb.event.CommandListener;
import com.mongodb.event.CommandStartedEvent;
import org.bson.Document;
import org.bson.codecs.configuration.CodecRegistries;
import org.bson.codecs.pojo.PojoCodecProvider;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.xcore.plugin.database.repository.MapDataRepository.InstalledMap;
import org.xcore.plugin.model.MapData;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** {@link MapDataRepository#findInstalled} finds what the lookups of one map find, in two reads. */
@Testcontainers(disabledWithoutDocker = true)
class MapDataInstalledLookupIntegrationTest {
    @Container
    private static final GenericContainer<?> MONGO = new GenericContainer<>("mongo:7.0").withExposedPorts(27017);

    private static final AtomicInteger reads = new AtomicInteger();
    private static MongoClient client;
    private MongoDatabase database;
    private MapDataRepository maps;

    @BeforeAll
    static void connect() {
        client = MongoClients.create(MongoClientSettings.builder()
                .applyConnectionString(new ConnectionString(
                        "mongodb://" + MONGO.getHost() + ":" + MONGO.getMappedPort(27017)))
                .codecRegistry(CodecRegistries.fromRegistries(MongoClientSettings.getDefaultCodecRegistry(),
                        CodecRegistries.fromProviders(PojoCodecProvider.builder().automatic(true).build())))
                .addCommandListener(new CommandListener() {
                    @Override
                    public void commandStarted(CommandStartedEvent event) {
                        if (List.of("find", "getMore").contains(event.getCommandName())) reads.incrementAndGet();
                    }
                }).build());
    }

    @AfterAll
    static void disconnect() {
        if (client != null) client.close();
    }

    @BeforeEach
    void setUp() {
        database = client.getDatabase("installed_maps");
        database.drop();
        var fixture = new MapDataRepositoryFixture();
        fixture.database = database;
        maps = fixture.build();
        maps.installedCustomMaps(List.of());
    }

    @Test
    void readsTwiceHoweverManyMapsAreInstalled() {
        for (int installed : new int[]{1, 10, 500}) {
            // Half of the files have no record, which cost the most queries one by one.
            database.getCollection("maps").drop();
            database.getCollection("maps").insertMany(IntStream.rangeClosed(0, installed / 2)
                    .mapToObj(i -> stored("Map " + i, "somebody", "map-" + i + ".msav", "pvp")).toList());
            var wanted = IntStream.range(0, installed)
                    .mapToObj(i -> new InstalledMap("map-" + i + ".msav", "Map " + i, "somebody")).toList();

            reads.set(0);
            var found = maps.findInstalled(wanted, "pvp");

            assertThat(reads.get()).as("reads for %s maps", installed).isEqualTo(2);
            assertThat(found).hasSize(installed);
            assertThat(found.getFirst().fileName).isEqualTo("map-0.msav");
        }
    }

    @Test
    void withoutRecordsEveryMapIsMissing() {
        assertThat(maps.findInstalled(List.of(), "pvp")).isEmpty();
        assertThat(maps.findInstalled(List.of(new InstalledMap("a.msav", "A", "somebody"),
                new InstalledMap(null, null, null)), "pvp")).containsExactly(null, null);
    }

    @Test
    void aRecordThatCannotBeDecodedDoesNotCostTheOtherMapsTheirs() {
        database.getCollection("maps").insertMany(List.of(
                stored("A", "somebody", "a.msav", "pvp").append("like", "many"),
                stored("B", "somebody", "b.msav", "pvp").append("like", 3)));

        var found = maps.findInstalled(List.of(new InstalledMap("a.msav", "A", "somebody"),
                new InstalledMap("b.msav", "B", "somebody")), "pvp");

        assertThat(found.get(0)).isNull();
        assertThat(found.get(1).like).isEqualTo(3);
    }

    @Test
    void findsTheRecordsTheLookupsOfOneMapFind() {
        int withRecord = 0;
        int withoutOwnFile = 0;
        for (int seed = 0; seed < 60; seed++) {
            var random = new Random(seed);
            database.getCollection("maps").drop();
            var rows = new ArrayList<Document>();
            for (int i = random.nextInt(120); i > 0; i--) {
                rows.add(stored(name(random), author(random), file(random),
                        pick(random, "pvp", "pvp", "pvp", "PvP", "attack", "p.p", null)));
            }
            // More records of one name and author than the lookups read.
            for (int i = random.nextInt(14); i > 0; i--) rows.add(stored("Crowd", "bob", file(random), "pvp"));
            Collections.shuffle(rows, random);
            if (!rows.isEmpty()) database.getCollection("maps").insertMany(rows);

            var installed = new ArrayList<InstalledMap>();
            for (int i = 0; i < 40; i++) {
                String file = file(random);
                installed.add(new InstalledMap(file, random.nextInt(8) == 0 ? "Crowd" : name(random),
                        author(random)));
            }
            maps.installedCustomMaps(installed.stream().map(InstalledMap::fileName)
                    .filter(file -> file != null && random.nextInt(3) > 0).toList());

            var found = maps.findInstalled(installed, "pvp");
            for (int i = 0; i < installed.size(); i++) {
                var map = installed.get(i);
                MapData own = maps.findByFileName(map.fileName(), "pvp").orElse(null);
                MapData expected = own != null ? own
                        : maps.find(map.name(), map.author(), "pvp", map.fileName()).orElse(null);
                assertThat(id(found.get(i))).as("seed %s, %s", seed, map).isEqualTo(id(expected));
                if (expected != null) withRecord++;
                if (expected != null && own == null) withoutOwnFile++;
            }
        }
        // The data reaches every rule, or the comparison above says little.
        assertThat(withRecord).isBetween(600, 2200);
        assertThat(withoutOwnFile).isGreaterThan(150);
    }

    @Test
    void foldsCaseAsTheDatabaseDoes() {
        // Latin, Greek, Cyrillic and Armenian without the two pairs Unicode 16 added, which only one
        // side may know, and letters whose case is odd or outside the basic plane.
        var letters = IntStream.concat(IntStream.range(1, 0x590), "\u212A\u2126\u1E9E\u1E9B\uD801\uDC00\uD801\uDC28".codePoints())
                .filter(c -> c != 0x19B && c != 0x264)
                .filter(c -> Character.toLowerCase(c) != c || Character.toUpperCase(c) != c)
                .mapToObj(Character::toString).toList();
        database.getCollection("maps").insertMany(letters.stream()
                .map(letter -> new Document("file_name", letter)).toList());

        for (String letter : letters) {
            var matched = database.getCollection("maps")
                    .find(com.mongodb.client.model.Filters.regex("file_name", "^\\Q" + letter + "\\E$", "i"))
                    .map(row -> row.getString("file_name")).into(new ArrayList<>());
            assertThat(letters.stream().filter(other -> MapRecordIndex.fold(other).equals(MapRecordIndex.fold(letter))))
                    .as("letters equal to %s (U+%04X)", letter, letter.codePointAt(0))
                    .containsExactlyInAnyOrderElementsOf(matched);
        }
    }

    /** A record as stored: a {@code null} field is sometimes missing and sometimes null. */
    private static Document stored(String name, String author, String file, String mode) {
        var record = new Document();
        if (name != null) record.append("name", name);
        if (author != null) record.append("author", author);
        if (file != null || name == null || name.length() % 2 == 0) record.append("file_name", file);
        if (mode != null) record.append("game_mode", mode);
        return record;
    }

    private static ObjectId id(MapData record) {
        return record == null ? null : record.id;
    }

    private static String name(Random random) {
        return odd(random, pick(random, "Alpha", "Beta", "Gamma", "Карта", "[red]Delta", "a.*b", "Unknown", null),
                random.nextInt(4));
    }

    private static String author(Random random) {
        return odd(random, pick(random, "bob", "bob", "[sky]bob", "Unknown", null), 0);
    }

    private static String file(Random random) {
        return odd(random, pick(random, "map.msav", "Unknown", "", null, "карта.msav", "x.msav", "y.msav", "z.msav"),
                random.nextInt(6));
    }

    private static String odd(Random random, String value, int suffix) {
        if (value == null || value.isEmpty() || value.equals("Unknown")) return value;
        String text = suffix == 0 ? value : suffix + value;
        return random.nextInt(5) == 0 ? text.toUpperCase(Locale.ROOT) : text;
    }

    private static String pick(Random random, String... values) {
        return Arrays.asList(values).get(random.nextInt(values.length));
    }
}
