package org.xcore.plugin.ui.menu.map;

import mindustry.maps.Map;
import org.xcore.plugin.model.MapData;
import org.xcore.plugin.service.MapService;
import org.xcore.plugin.service.map.MapPreviewService;
import org.xcore.plugin.session.Session;

import java.util.Objects;

import static com.ospx.flubundle.Bundle.args;
import static mindustry.Vars.state;
import static org.xcore.plugin.ui.kit.Texts.t;

/** Resolves file names, map names and stored ids to the same map and builds its details page. */
record MapDetails(MapService mapService, MapPreviewService previewService, Session session) {
    MapUiModel build(MapUiModel current, String mapId) {
        return build(current, mapId, null);
    }

    MapUiModel build(MapUiModel current, String mapId, MapData preloadedData) {
        MapData data = preloadedData;
        if (data == null && current.resolvedDetails() != null) {
            MapData existing = current.resolvedDetails();
            if (isSameMap(mapId, existing.fileName) || (existing.id != null && mapId.equals(existing.id.toHexString()))) {
                data = existing;
            }
        }
        Map mindustryMap = findMindustryMap(mapId, data);
        if (mindustryMap == null && data != null) {
            mindustryMap = mapService.findPersistedMap(data);
        }

        String name = data != null ? data.name : (mindustryMap != null ? mindustryMap.plainName() : t(session, "unknown"));
        String author = data != null ? data.author : (mindustryMap != null ? mindustryMap.author() : t(session, "unknown"));
        String desc = mindustryMap != null ? mindustryMap.description() : "";
        int w = mindustryMap != null ? mindustryMap.width : 0;
        int h = mindustryMap != null ? mindustryMap.height : 0;
        String rawMode = (state.rules != null && state.rules.mode() != null)
                ? state.rules.mode().name()
                : (data != null && data.gameMode != null && !data.gameMode.isBlank() ? data.gameMode : "survival");
        String mode = rawMode;
        String modeKey = "gamemode-" + rawMode.toLowerCase();
        String localizedMode = session.locale().t(modeKey);
        if (localizedMode != null && !localizedMode.equals(modeKey)) {
            mode = localizedMode;
        }
        boolean isCur = mindustryMap != null && state.map != null && Objects.equals(mindustryMap.file, state.map.file);

        long plays = data != null ? data.playedTimes : 0L;
        long playsYear = data != null ? data.playedTimesYear : 0L;
        String last = (data == null || data.playedTimes == 0)
                ? t(session, "never")
                : formatDuration((int) ((System.currentTimeMillis() - data.lastPlayedTime) / 60000));

        String minTime = data != null ? formatDuration((int) (data.minimumGameTime / 60000)) : "-";
        String avgTime = data != null ? formatDuration((int) (data.averageGameTime / 60000)) : "-";
        String maxTime = data != null ? formatDuration((int) (data.maximumGameTime / 60000)) : "-";

        int rep = data != null ? data.reputation : 0;
        double pop = data != null ? data.popularity : 0.0;
        double interest = data != null ? data.interest : 0.0;
        int likes = data != null ? data.like : 0;
        int dislikes = data != null ? data.dislike : 0;
        int approval = (likes + dislikes == 0) ? 0 : (int) Math.round((double) likes * 100 / (likes + dislikes));

        Boolean vote = (session.data != null && session.data.mapVotes != null && data != null && data.id != null)
                ? session.data.mapVotes.get(data.id.toString()) : null;

        String cachedRegion = previewService.getCachedRegionName(mindustryMap);
        boolean loading = (cachedRegion == null && mindustryMap != null);

        String canonicalMapId = idOf(mindustryMap, data, mapId);
        boolean sameMap = isSameMap(canonicalMapId, current.selectedMapId());
        boolean rtvActive = sameMap && current.rtvActive();
        int rtvVotes = sameMap ? current.rtvVotes() : 0;
        int rtvVotesReq = sameMap ? current.rtvVotesRequired() : 0;
        int rtvSec = sameMap ? current.rtvRemainingSeconds() : 0;
        boolean adminConfirming = sameMap && current.adminForceConfirming();
        long adminExpire = sameMap ? current.adminConfirmExpireMillis() : 0L;

        return new MapUiModel(
                MapUiModel.ViewMode.DETAILS,
                current.playerUuid(),
                current.isAdmin(),
                current.searchQuery(),
                current.page(),
                current.totalPages(),
                current.displayedMaps(),
                current.totalMapsCount(),
                canonicalMapId,
                name,
                author,
                desc,
                w, h,
                mode,
                isCur,
                plays,
                playsYear,
                last,
                minTime,
                avgTime,
                maxTime,
                rep,
                pop,
                interest,
                likes,
                dislikes,
                approval,
                vote,
                loading,
                cachedRegion,
                rtvActive, rtvVotes, rtvVotesReq, rtvSec,
                adminConfirming, adminExpire,
                data
        );
    }

    boolean isSameMap(String id1, String id2) {
        if (Objects.equals(id1, id2)) return true;
        if (id1 == null || id2 == null) return false;
        Map m1 = findMindustryMap(id1);
        Map m2 = findMindustryMap(id2);
        if (m1 != null && m2 != null) {
            return m1 == m2
                    || (m1.file != null && m2.file != null && Objects.equals(m1.file, m2.file));
        }
        return false;
    }

    Map findMindustryMap(String mapId) {
        return findMindustryMap(mapId, null);
    }

    Map findMindustryMap(String mapId, MapData details) {
        if (mapId == null || mapId.isBlank()) return null;
        Map byFile = mapService.findMapByFileName(mapId);
        if (byFile != null) return byFile;
        Map byName = mapService.findMap(mapId);
        if (byName != null) return byName;
        if (details != null && details.id != null && mapId.equals(details.id.toHexString())) {
            return mapService.findPersistedMap(details);
        }
        return null;
    }

    static String idOf(Map map, MapData data, String fallback) {
        if (map != null) return map.file != null ? map.file.name() : map.plainName();
        return data != null && data.id != null ? data.id.toHexString() : fallback;
    }

    private String formatDuration(int minutes) {
        if (minutes < 0) return "-";
        if (minutes == 0) {
            return t(session, "player-menu-time-minutes", args("value", 0));
        }
        int days = minutes / (60 * 24);
        int hours = (minutes / 60) % 24;
        int mins = minutes % 60;
        StringBuilder result = new StringBuilder();
        if (days > 0) {
            result.append(t(session, "player-menu-time-days", args("value", days))).append(" ");
        }
        if (hours > 0) {
            result.append(t(session, "player-menu-time-hours", args("value", hours))).append(" ");
        }
        if (mins > 0 || result.isEmpty()) {
            result.append(t(session, "player-menu-time-minutes", args("value", mins)));
        }
        return result.toString().trim();
    }
}
