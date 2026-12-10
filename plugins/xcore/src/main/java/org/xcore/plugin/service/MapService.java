package org.xcore.plugin.service;

import arc.struct.Seq;
import arc.util.Strings;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.game.Gamemode;
import mindustry.maps.Map;
import org.xcore.plugin.common.TextUtils;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.EventDataRepository;
import org.xcore.plugin.database.repository.MapDataRepository;
import org.xcore.plugin.model.EventData;
import org.xcore.plugin.model.MapData;

import java.util.Objects;

import static mindustry.Vars.maps;

/** Finds installed maps and decides which map may come next, honouring a running event. */
@Singleton
@RequiredArgsConstructor
public class MapService {
    private final EventDataRepository eventDataRepository;
    private final MapDataRepository mapDataRepository;
    private final TomlXcoreConfig config;

    public Seq<Map> getAvailableMaps() {
        return maps.customMaps().isEmpty() ? maps.defaultMaps() : maps.customMaps();
    }

    /** By 1-based index in {@link #getAvailableMaps()}, else by name. */
    public Map findMap(String nameOrIndex) {
        var available = getAvailableMaps();
        int index = Strings.parseInt(nameOrIndex, -1) - 1;
        if (index >= 0 && index < available.size) {
            return available.get(index);
        }
        return available.find(map -> TextUtils.deepEquals(map.name(), nameOrIndex));
    }

    public Map findPersistedMap(MapData mapData) {
        if (mapData == null) {
            return null;
        }

        String targetFileName = (mapData.fileName != null && !mapData.fileName.isBlank())
                ? mapData.fileName.trim()
                : null;
        Map byFile = findMapByFileName(targetFileName);
        if (byFile != null) return byFile;
        Map fallbackMatch = null;

        for (Map map : getAvailableMaps()) {
            if (fallbackMatch == null && Objects.equals(map.plainName(), mapData.name)
                    && (Objects.equals(map.author(), mapData.author) || Objects.equals(map.plainAuthor(), mapData.author))) {
                fallbackMatch = map;
            }
        }
        return fallbackMatch;
    }

    public Map findMapByFileName(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return null;
        }

        String normalized = fileName.trim();
        var available = getAvailableMaps();
        Map exact = available.find(map -> map.file != null && map.file.name().equals(normalized));
        if (exact != null) return exact;
        var aliases = available.select(map -> map.file != null && map.file.name().equalsIgnoreCase(normalized));
        return aliases.size == 1 ? aliases.first() : null;
    }

    public Map resolveNextMap(Gamemode mode, Map previous) {
        Map eventMap = findActiveEventMap();
        if (eventMap != null) {
            return eventMap;
        }

        return maps.getNextMap(mode, previous);
    }

    /** Any map may be played, except during an event, which allows only its own map. */
    public boolean isAllowedEventMap(Map target) {
        EventData event = getActiveEventOrNull();
        if (event == null) {
            return true;
        }

        Map eventMap = findActiveEventMap();
        if (eventMap == null || target == null) {
            return false;
        }
        return target == eventMap
                || (target.file != null && eventMap.file != null && target.file.equals(eventMap.file));
    }

    private Map findActiveEventMap() {
        EventData event = getActiveEventOrNull();
        if (event == null) {
            return null;
        }

        MapData mapData = mapDataRepository.findById(event.map);
        if (mapData == null) {
            return null;
        }

        return findPersistedMap(mapData);
    }

    private EventData getActiveEventOrNull() {
        if (!"event".equals(config.server.name)) {
            return null;
        }

        EventData event = eventDataRepository.findActive().orElse(null);
        return event != null && event.isActive ? event : null;
    }
}
