package org.xcore.plugin.map;

import arc.Core;
import arc.math.Mathf;
import arc.struct.ObjectMap;
import arc.struct.Seq;
import arc.util.Log;
import io.avaje.inject.PostConstruct;
import io.avaje.inject.PreDestroy;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import mindustry.Vars;
import mindustry.game.EventType.PlayEvent;
import mindustry.game.Gamemode;
import mindustry.maps.Map;
import mindustry.maps.Maps.MapProvider;
import org.bson.types.ObjectId;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.EventDataRepository;
import org.xcore.plugin.database.repository.MapDataRepository;
import org.xcore.plugin.event.EventSubscriptions;
import org.xcore.plugin.model.EventData;
import org.xcore.plugin.model.MapData;
import org.xcore.plugin.service.EventService;
import org.xcore.plugin.startup.ShutdownOrder;

import java.util.List;

@Singleton
public class SmartMapSelector implements MapProvider {

    private static final String HISTORY_KEY = "xcore-recent-maps";
    private static final int HISTORY_SIZE = 5;
    /** Paths of the maps played last, newest last, kept in the server settings so a restart or map reload does not forget them. */
    private Seq<String> recentMaps;
    private final EventSubscriptions subscriptions = new EventSubscriptions();

    private final TomlXcoreConfig config;

    private final EventDataRepository eventDataRepository;
    private final MapDataRepository mapDataRepository;

    private final EventService eventService;
    private final Async async;

    /**
     * The map records, read off the game thread at startup and whenever a round starts. The next map
     * is chosen at game over on the game thread, which must not wait on storage, so a rating given
     * during the round counts from the next round on.
     */
    private List<MapData> records = List.of();

    @Inject
    public SmartMapSelector(TomlXcoreConfig config, EventDataRepository eventDataRepository, MapDataRepository mapDataRepository,
                            EventService eventService, Async async) {
        this.config = config;
        this.eventDataRepository = eventDataRepository;
        this.mapDataRepository = mapDataRepository;
        this.eventService = eventService;
        this.async = async;
    }

    @PostConstruct
    public void start() {
        // recorded when a map starts, so votes, events and the map running at a restart count too
        subscriptions.on(PlayEvent.class, event -> {
            played(Vars.state.map);
            loadRecords();
        });
        loadRecords();
    }

    private void loadRecords() {
        async.supply(mapDataRepository::findAll).thenMain((found, error) -> {
            if (error != null) {
                Log.err("Cannot read the map records for the rotation; the last ones read stay in use", error);
                return;
            }
            records = found;
        });
    }

    /**
     * The record with this id as read at the start of the round. A record created since then, or one
     * asked for before the first read finished, is read from storage.
     */
    public MapData record(ObjectId id) {
        if (id == null) return null;
        for (MapData record : records) {
            if (id.equals(record.id)) return record;
        }
        // shortcut: blocks the game thread on a miss; only the event server asks for event maps, and its
        // event state is still read synchronously too. Move both off the game thread together.
        return mapDataRepository.findById(id);
    }

    @PreDestroy(priority = ShutdownOrder.STOP_PRODUCERS)
    public void stop() {
        subscriptions.close();
    }

    void played(Map map) {
        if (map == null || map.file == null) return; // the empty placeholder map has no file
        Seq<String> recent = recentMaps();
        String path = map.file.path();
        if (!recent.isEmpty() && recent.peek().equals(path)) return;
        recent.add(path);
        if (recent.size > HISTORY_SIZE) recent.remove(0);
        if (Core.settings != null) {
            Core.settings.put(HISTORY_KEY, recent.toString("\n"));
            Core.settings.forceSave();
        }
    }

    @Override
    public Map next(Gamemode mode, Map previous) {
        if ("event".equals(config.server.name)) {
            eventService.checkTimedEvents();

            var activeEventOpt = eventDataRepository.findActive();
            if (activeEventOpt.isPresent()) {
                Map map = findMindustryMap(activeEventOpt.get().map);
                if (map != null) return map;
            }

            var nextEventOpt = eventDataRepository.findNextScheduled();
            if (nextEventOpt.isPresent()) {
                EventData nextEvent = nextEventOpt.get();
                eventDataRepository.activateEvent(nextEvent);

                Map map = findMindustryMap(nextEvent.map);
                if (map != null) return map;
            }

            if (config.eventHub.enabled && config.eventHub.mapId != null && !config.eventHub.mapId.isEmpty()) {
                if (ObjectId.isValid(config.eventHub.mapId)) {
                    Map map = findMindustryMap(new ObjectId(config.eventHub.mapId));
                    if (map != null) return map;
                } else {
                    Log.err("Invalid eventHubMapID");
                }
            }
        }

        Seq<String> recent = recentMaps();
        Seq<Map> allMaps = Vars.maps.customMaps().isEmpty() ? Vars.maps.defaultMaps() : Vars.maps.customMaps();
        Seq<Map> candidates = allMaps.select(m -> !recent.contains(m.file.path()));

        if (candidates.isEmpty()) candidates = allMaps;
        if (candidates.isEmpty()) return null;

        // A record belongs to its own file while that file is installed; another file with the
        // same map name and author does not borrow its rating (MapDataRepository.resolve).
        // resolve() matches the mode anyway: only this mode's records are scanned per candidate.
        String modeName = mode.name();
        List<MapData> records = this.records.stream()
                .filter(r -> modeName.equals(r.gameMode)).toList();
        java.util.Set<String> installed = new java.util.HashSet<>();
        for (Map m : allMaps) installed.add(m.file.name().toLowerCase(java.util.Locale.ROOT));
        java.util.function.Predicate<String> isInstalled =
                file -> installed.contains(file.toLowerCase(java.util.Locale.ROOT));
        ObjectMap<Map, MapData> statsMap = new ObjectMap<>();
        for (Map m : candidates) {
            MapData stats = MapDataRepository.resolve(records, m.file.name(), m.plainName(), m.author(),
                    mode.name(), isInstalled);
            if (stats != null) statsMap.put(m, stats);
        }

        Seq<Map> poolA = candidates.copy().sort((arc.func.Floatf<Map>) m -> {
            MapData s = statsMap.get(m);
            return s == null ? 0f : (float) -((double) s.reputation - s.popularity);
        });
        poolA.truncate(Math.min(poolA.size, 10));

        Seq<Map> poolB = candidates.copy().sort((arc.func.Floatf<Map>) m -> {
            MapData s = statsMap.get(m);
            return s == null ? 0f : (float) -s.interest;
        });
        poolB.truncate(Math.min(poolB.size, 10));

        Seq<Map> poolC = candidates.copy().sort((arc.func.Floatf<Map>) m -> {
            MapData s = statsMap.get(m);
            return s == null ? 0 : s.playedTimesYear;
        });
        poolC.truncate(Math.min(poolC.size, 5));

        Seq<Map> poolD = candidates;

        float chance = Mathf.random(1f);
        Map selectedMap;

        if (chance < 0.4f && !poolA.isEmpty()) {
            selectedMap = poolA.random();
        } else if (chance < 0.7f && !poolB.isEmpty()) {
            selectedMap = poolB.random();
        } else if (chance < 0.9f && !poolC.isEmpty()) {
            selectedMap = poolC.random();
        } else {
            selectedMap = poolD.random();
        }

        return selectedMap;
    }

    private Seq<String> recentMaps() {
        if (recentMaps == null) {
            String saved = Core.settings == null ? "" : Core.settings.getString(HISTORY_KEY, "");
            recentMaps = Seq.with(saved.split("\n")).select(name -> !name.isEmpty());
        }
        return recentMaps;
    }

    private Map findMindustryMap(ObjectId mapId) {
        MapData data = record(mapId);
        if (data == null) return null;

        return Vars.maps.all().find(m ->
                m.plainName().equals(data.name) &&
                m.author().equals(data.author)
        );
    }
}
