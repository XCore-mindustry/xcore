package org.xcore.crucible;

import arc.Core;
import arc.Settings;
import arc.files.Fi;
import arc.math.Mathf;
import arc.mock.MockApplication;
import arc.mock.MockAudio;
import arc.mock.MockFiles;
import arc.mock.MockGraphics;
import arc.util.Log;
import arc.util.Time;
import arc.util.pooling.Pools;
import arc.struct.ObjectMap;
import arc.struct.Seq;
import arc.util.serialization.JsonValue;
import arc.util.serialization.Jval;
import mindustry.Vars;
import mindustry.ai.BlockIndexer;
import mindustry.ai.ControlPathfinder;
import mindustry.ai.Pathfinder;
import mindustry.ai.WaveSpawner;
import mindustry.async.AsyncCore;
import mindustry.content.Blocks;
import mindustry.core.ContentLoader;
import mindustry.core.FileTree;
import mindustry.core.GameState;
import mindustry.core.Logic;
import mindustry.core.Platform;
import mindustry.core.World;
import mindustry.entities.EntityCollisions;
import mindustry.entities.EntityGroup;
import mindustry.entities.Lightning;
import mindustry.entities.bullet.BulletType;
import mindustry.game.FogControl;
import mindustry.game.Rules;
import mindustry.game.Team;
import mindustry.game.Universe;
import mindustry.game.Waves;
import mindustry.gen.Groups;
import mindustry.graphics.CacheLayer;
import mindustry.io.JsonIO;
import mindustry.logic.GlobalVars;
import mindustry.mod.DataAssetCache;
import mindustry.mod.Mods;
import mindustry.mod.data.ContentAsset;
import mindustry.mod.data.PatchAsset;
import mindustry.net.Net;
import mindustry.type.UnitType;
import mindustry.world.Block;
import mindustry.world.Tile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * The real game in this process: content, logic and unit physics, without a network, a window or a
 * clock. Time moves by {@link #tick()} only, one sixtieth of a second each.
 *
 * <p>The engine lives in static fields, so there is one per process and one thread may use it.
 *
 * <p>The same fight with the same seed gives the same result, whatever was fought before it. For
 * that {@link #open} resets what the engine itself keeps between games: its clock, its entity ids
 * and its object pools, whose bullets come back with the timers of their previous life.
 */
public final class Engine {
    private static Engine instance;

    private final Fi dataDirectory;
    private Mode mode;

    private Engine(Fi dataDirectory) {
        this.dataDirectory = dataDirectory;
    }

    /** The engine of this process, started on the first call. */
    public static synchronized Engine get() {
        if (instance == null) {
            instance = start();
        }
        return instance;
    }

    private static Engine start() {
        if (Vars.content != null) {
            throw new IllegalStateException("Crucible needs a process where nothing else has loaded Mindustry");
        }
        Engine engine = new Engine(new Fi(temporaryDirectory()));
        Log.level = Log.LogLevel.err;
        Core.settings = new Settings();
        Core.app = new MockApplication();
        Core.files = new MockFiles();
        Core.audio = new MockAudio();
        Core.graphics = new MockGraphics() {
            @Override
            public float getDeltaTime() {
                return 1f / Time.toSeconds;
            }
        };
        Core.settings.setDataDirectory(engine.dataDirectory);
        Vars.headless = true;
        Vars.loadLocales = false;
        Vars.platform = new Platform() {
        };
        Vars.net = new Net(null);
        createParts();
        Vars.content.createBaseContent();
        Vars.logic = new Logic();
        Vars.content.init();
        Vars.emptyTile = new Tile(Short.MAX_VALUE - 20, Short.MAX_VALUE - 20);
        Time.setDeltaProvider(() -> 1f);
        return engine;
    }

    /**
     * What {@code Vars.init()} makes, less the maps, mods and versions: those read files that only
     * the packaged game has, and no fight needs them.
     */
    private static void createParts() {
        Groups.init();
        CacheLayer.init();
        Vars.dataDirectory = Core.settings.getDataDirectory();
        Vars.assetCacheDirectory = Vars.dataDirectory.child("assetCache");
        Vars.tree = new FileTree();
        Vars.mods = new Mods();
        Vars.content = new ContentLoader();
        Vars.waves = new Waves();
        Vars.collisions = new EntityCollisions();
        Vars.world = new World();
        Vars.universe = new Universe();
        Vars.asyncCore = new AsyncCore();
        Vars.spawner = new WaveSpawner();
        Vars.indexer = new BlockIndexer();
        Vars.pathfinder = new Pathfinder();
        Vars.controlPath = new ControlPathfinder();
        Vars.fogControl = new FogControl();
        Vars.logicVars = new GlobalVars();
        Vars.assetCache = new DataAssetCache();
        Vars.state = new GameState();
    }

    private static java.io.File temporaryDirectory() {
        try {
            java.io.File directory = Files.createTempDirectory("crucible").toFile();
            Runtime.getRuntime().addShutdownHook(new Thread(() -> new Fi(directory).deleteDirectory()));
            return directory;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Starts a new game on an empty map of one floor, with the patches and the mode in the order a
     * server applies them.
     *
     * @return what the engine did not like about the patches and rules; it plays on without those lines
     */
    public List<String> open(Mode next, Patches patches, Block floor, int width, int height, long seed) {
        close();
        resetLeftovers();
        Mathf.rand.setSeed(seed);
        mode = next;

        Rules rules = new Rules();
        next.rules(rules);
        Vars.state.rules = rules;
        List<String> problems = new ArrayList<>();
        if (!patches.sources().isEmpty()) {
            Vars.state.data.load(patches.assets());
            for (PatchAsset patch : Vars.state.data.getPatches()) {
                report(problems, patch.path, patch.warnings, patch.error);
            }
            for (ContentAsset content : Vars.state.data.getContent()) {
                report(problems, content.path, content.warnings, content.errored);
            }
        }
        next.enter();
        forgetEstimates();

        Vars.world.loadGenerator(width, height, tiles -> {
            for (int x = 0; x < width; x++) {
                for (int y = 0; y < height; y++) {
                    tiles.set(x, y, new Tile(x, y, floor, Blocks.air, Blocks.air));
                }
            }
        });
        Vars.logic.play();
        // A server reads its rules file at this point, over the rules of the mode.
        if (patches.rules() != null) {
            applyRules(patches.rules(), problems);
        }
        keepToTheFight(Vars.state.rules);
        // Loading a world draws random numbers too.
        Mathf.rand.setSeed(seed);
        return List.copyOf(problems);
    }

    private static void report(List<String> problems, String path, Seq<String> warnings, boolean failed) {
        warnings.each(warning -> problems.add(path + ": " + warning));
        if (failed && warnings.isEmpty()) {
            problems.add(path + ": the engine could not load it");
        }
    }

    private static void applyRules(String text, List<String> problems) {
        JsonValue json;
        try {
            json = JsonIO.json.fromJson(null, Jval.read(text).toString(Jval.Jformat.plain));
            JsonIO.json.readFields(Vars.state.rules, json);
        } catch (RuntimeException e) {
            // The server goes on without the file.
            problems.add("rules.hjson: " + e.getMessage());
            return;
        }
        for (JsonValue rule : json) {
            if (!JsonIO.json.getFields(Rules.class).containsKey(rule.name)) {
                problems.add("rules.hjson: there is no rule " + rule.name);
            }
        }
    }

    /** Whatever the mode wants, nothing but the two sides may act on the field. */
    private static void keepToTheFight(Rules rules) {
        rules.pvp = true;
        rules.waves = false;
        rules.waveTimer = false;
        rules.attackMode = false;
        rules.canGameOver = false;
        rules.fog = false;
        rules.unitCap = Integer.MAX_VALUE / 2;
    }

    /** Ends the game and takes the mode and the patches back, in the reverse order. */
    public void close() {
        if (mode != null) {
            mode.exit();
            mode = null;
        }
        Vars.logic.reset();
    }

    public void tick() {
        Vars.asyncCore.begin();
        Vars.logic.update();
        Vars.asyncCore.end();
    }

    /** The team that attacks. */
    static Team attackers() {
        return Team.sharded;
    }

    /** The team that defends. */
    static Team defenders() {
        return Team.crux;
    }

    private static void resetLeftovers() {
        try {
            field(Time.class, "timeRaw").setDouble(null, 0);
            field(Time.class, "globalTimeRaw").setDouble(null, 0);
            field(EntityGroup.class, "lastId").setInt(null, 0);
            field(Lightning.class, "lastSeed").setInt(null, 0);
            ((ObjectMap<?, ?>) field(Pools.class, "typePools").get(null)).clear();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("This Mindustry version keeps its clock, ids or pools elsewhere", e);
        }
        Time.time = 0f;
        Time.globalTime = 0f;
    }

    /** The engine estimates damage once and keeps it, whatever patches do to the weapon later. */
    private static void forgetEstimates() {
        try {
            Field bullet = field(BulletType.class, "cachedDps");
            for (BulletType type : Vars.content.bullets()) {
                bullet.setFloat(type, -1f);
            }
            Field unit = field(UnitType.class, "dpsEstimate");
            for (UnitType type : Vars.content.units()) {
                unit.setFloat(type, -1f);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("This Mindustry version keeps its damage estimates elsewhere", e);
        }
    }

    private static Field field(Class<?> type, String name) throws NoSuchFieldException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
