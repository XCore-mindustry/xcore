package org.xcore.plugin.ui.menu.map;

import arc.util.Strings;
import lombok.RequiredArgsConstructor;
import mindustry.maps.Map;
import mindustry.ui.builder.MenuResult;
import org.bson.types.ObjectId;
import org.xcore.plugin.common.PLog;
import org.xcore.plugin.concurrent.MainThreadDispatcher;
import org.xcore.plugin.database.repository.MapDataRepository;
import org.xcore.plugin.model.MapData;
import org.xcore.plugin.permission.PermissionNodes;
import org.xcore.plugin.service.MapService;
import org.xcore.plugin.service.map.MapContentHashService;
import org.xcore.plugin.service.map.MapPreviewService;
import org.xcore.plugin.service.map.MapReputationService;
import org.xcore.plugin.service.map.MapSummaryCache;
import org.xcore.plugin.service.map.MapVoteObserverService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.ui.kit.Screen;
import org.xcore.plugin.vote.SkipVoteService;
import org.xcore.ui.VNode;
import org.xcore.ui.runtime.ActionRouter;
import org.xcore.ui.runtime.ControllerContext;
import org.xcore.ui.runtime.Effect;
import org.xcore.ui.runtime.SlotKey;
import org.xcore.ui.runtime.UiController;
import org.xcore.ui.runtime.UpdateResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import static com.ospx.flubundle.Bundle.args;
import static mindustry.Vars.state;
import static org.xcore.plugin.ui.kit.Texts.t;

/**
 * Coordinates the maps menu of one player: the list, the page of a map with its preview and
 * stored numbers, the votes on it and the vote to play it. {@link MapUiView} draws it.
 */
@RequiredArgsConstructor
public class MapUiController implements UiController<MapUiModel, MapUiEvent> {

    public static final SlotKey<Object> SLOT_MAP_TABLE = SlotKey.of("slot_map_table");
    public static final SlotKey<Object> SLOT_PREVIEW = SlotKey.of("slot_preview");
    public static final SlotKey<Object> SLOT_REPUTATION = SlotKey.of("slot_reputation");
    public static final SlotKey<Object> SLOT_RTV = SlotKey.of("slot_rtv");

    /** Keys of the loads of the map the details view shows: opening another supersedes them. */
    public static final String DETAILS = "details";
    public static final String PREVIEW = "preview";

    public static final int MAPS_PER_PAGE = 10;

    private final MapService mapService;
    private final SkipVoteService skipVotes;
    private final MapReputationService reputation;
    private final MapDataRepository mapDataRepository;
    private final MapPreviewService previewService;
    private final MapVoteObserverService observerService;
    private final MapContentHashService hashService;
    private final MapSummaryCache summaryCache;
    private final MapUiView view;
    private final Session session;
    /** Opens the editor of a new event for a map; {@code null} on a server that holds no events. */
    private Consumer<MapData> eventCreator;

    /**
     * Gives the map a button that starts an event for it.
     *
     * @param eventCreator gets the map's record, or {@code null} for a map that has none yet
     */
    public MapUiController offerEvent(Consumer<MapData> eventCreator) {
        this.eventCreator = eventCreator;
        return this;
    }

    @Override
    public UpdateResult<MapUiModel> update(MapUiModel model, MapUiEvent event, ControllerContext ctx) {
        return switch (event) {
            case MapUiEvent.DetailsReady(var mapId, var data) -> {
                if (model.mode() != MapUiModel.ViewMode.DETAILS || !isSameMap(mapId, model.selectedMapId())) {
                    yield UpdateResult.of(model);
                }
                yield UpdateResult.rerender(loadDetailsModel(model, model.selectedMapId(), data));
            }
            case MapUiEvent.DetailsFailed(var mapId) -> {
                if (model.mode() == MapUiModel.ViewMode.DETAILS
                        && isSameMap(mapId, model.selectedMapId())) {
                    session.locale().send("error-map-not-found");
                }
                yield UpdateResult.of(model);
            }
            case MapUiEvent.SummariesReady() -> {
                cachedMapSummaries = null;
                yield model.mode() == MapUiModel.ViewMode.BROWSER
                        ? UpdateResult.patch(filterAndPaginate(model, model.page()), Screen.slots(SLOT_MAP_TABLE))
                        : UpdateResult.of(model);
            }
            // --- Browser Search & Pagination ---
            case MapUiEvent.SearchChanged(var query) -> {
                MapUiModel updated = filterAndPaginate(model.withSearchQuery(query), 1);
                yield UpdateResult.patch(updated, Screen.slots(SLOT_MAP_TABLE));
            }
            case MapUiEvent.NextPage() -> {
                MapUiModel updated = filterAndPaginate(model, model.page() + 1);
                yield UpdateResult.patch(updated, Screen.slots(SLOT_MAP_TABLE));
            }
            case MapUiEvent.PrevPage() -> {
                MapUiModel updated = filterAndPaginate(model, model.page() - 1);
                yield UpdateResult.patch(updated, Screen.slots(SLOT_MAP_TABLE));
            }
            case MapUiEvent.ChangePage(int newPage) -> {
                MapUiModel updated = filterAndPaginate(model, newPage);
                yield UpdateResult.patch(updated, Screen.slots(SLOT_MAP_TABLE));
            }

            // --- Navigation: Browser -> Details ---
            case MapUiEvent.OpenMapDetails(var mapId) -> {
                MapUiModel details = loadDetailsModel(model, mapId);
                String selectedId = details.selectedMapId();
                observerService.registerViewing(model.playerUuid(), selectedId);
                // Keyed: opening another map supersedes what is still loading for this one.
                yield UpdateResult.rerender(details)
                        .effect(DETAILS, loadDetails(selectedId))
                        .effect(PREVIEW, loadPreview(selectedId));
            }

            // --- Navigation: Details -> Browser ---
            case MapUiEvent.BackToBrowser() -> {
                observerService.unregisterViewing(model.playerUuid());
                MapUiModel browser = filterAndPaginate(model.withMode(MapUiModel.ViewMode.BROWSER), model.page())
                        .withResolvedDetails(null);
                yield UpdateResult.rerender(browser);
            }

            // --- Async Preview Callbacks ---
            case MapUiEvent.PreviewReady(var mapId, var region) -> {
                if (!isSameMap(mapId, model.selectedMapId())) yield UpdateResult.of(model);
                yield UpdateResult.patch(model.withPreview(region, false), Screen.slots(SLOT_PREVIEW));
            }
            case MapUiEvent.PreviewFailed(var mapId) -> {
                if (!isSameMap(mapId, model.selectedMapId())) yield UpdateResult.of(model);
                yield UpdateResult.patch(model.withPreview(null, false), Screen.slots(SLOT_PREVIEW));
            }

            // --- Optimistic Reputation (Like / Dislike) ---
            case MapUiEvent.ToggleReputation(boolean like) -> {
                MapData mapData = model.resolvedDetails();
                if (mapData == null) {
                    yield UpdateResult.of(model);
                }

                Boolean current = model.playerVote();
                boolean isRevoking = (current != null && current == like);
                Boolean next = isRevoking ? null : like;

                int likeDelta = 0;
                int dislikeDelta = 0;
                if (current == null) {
                    if (like) likeDelta = 1; else dislikeDelta = 1;
                } else if (isRevoking) {
                    if (like) likeDelta = -1; else dislikeDelta = -1;
                } else {
                    if (like) { likeDelta = 1; dislikeDelta = -1; }
                    else { likeDelta = -1; dislikeDelta = 1; }
                }

                int newLikes = Math.max(0, model.likes() + likeDelta);
                int newDislikes = Math.max(0, model.dislikes() + dislikeDelta);
                int newRep = model.reputation() + (likeDelta - dislikeDelta);
                int newApproval = (newLikes + newDislikes == 0) ? 0 : (int) Math.round((double) newLikes * 100 / (newLikes + newDislikes));

                MapUiModel updated = model.withReputation(next, newRep, newLikes, newDislikes, newApproval);

                // Async persistence to MongoDB and session data
                if (session.player != null) {
                    reputation.handleReputation(session.player, like, isRevoking, mapData);
                }

                summaryCache.patchVoteOptimistic(model.selectedMapId(), mapData.gameMode, likeDelta, dislikeDelta);

                cachedMapSummaries = null;

                yield UpdateResult.patch(updated, Screen.slots(SLOT_REPUTATION));
            }

            // --- Live RTV Vote Observer Callbacks ---
            case MapUiEvent.RtvVoteUpdated(var mapId, int votes, int req, int remainingSec) -> {
                if (!isSameMap(mapId, model.selectedMapId())) yield UpdateResult.of(model);
                yield UpdateResult.patch(model.withRtvStatus(true, votes, req, remainingSec), Screen.slots(SLOT_RTV));
            }
            case MapUiEvent.RtvVoteEnded() ->
                UpdateResult.patch(model.withRtvStatus(false, 0, 0, 0), Screen.slots(SLOT_RTV));

            // --- Player Trigger RTV ---
            case MapUiEvent.TriggerRtv() -> {
                Map mindustryMap = findMindustryMap(model.selectedMapId(), model.resolvedDetails());
                if (mindustryMap != null && session.player != null) {
                    skipVotes.startRtvSession(session.player, mindustryMap, true, false);
                }
                yield UpdateResult.patch(model.withRtvStatus(true, 1, 1, 30), Screen.slots(SLOT_RTV));
            }

            // --- Admin Force RTV (2-Click Confirmed) ---
            case MapUiEvent.AdminForceRtvClick() -> {
                if (!model.isAdmin() || !session.allowed(PermissionNodes.MAPS_FORCE_RTV)) {
                    yield UpdateResult.of(model);
                }
                long now = System.currentTimeMillis();
                if (model.adminForceConfirming() && now < model.adminConfirmExpireMillis()) {
                    Map mindustryMap = findMindustryMap(model.selectedMapId(), model.resolvedDetails());
                    if (mindustryMap != null && session.player != null) {
                        skipVotes.startRtvSession(session.player, mindustryMap, true, true);
                    }
                    yield UpdateResult.close(model);
                } else {
                    MapUiModel confirming = model.withAdminConfirm(true, now + 3000L);
                    yield UpdateResult.patch(confirming, Screen.slots(SLOT_RTV));
                }
            }
            case MapUiEvent.AdminCancelForceRtv() ->
                UpdateResult.patch(model.withAdminConfirm(false, 0L), Screen.slots(SLOT_RTV));

            // --- Close ---
            case MapUiEvent.CreateEvent() -> {
                if (eventCreator == null || model.mode() != MapUiModel.ViewMode.DETAILS) {
                    yield UpdateResult.of(model);
                }
                observerService.unregisterViewing(model.playerUuid());
                // The editor takes the place of this dialog, so it opens once this press is dealt with.
                MapData map = model.resolvedDetails();
                yield UpdateResult.of(model).effect(dialog -> eventCreator.accept(map));
            }

            case MapUiEvent.Close() -> {
                closed(model);
                yield UpdateResult.close(model);
            }
        };
    }

    @Override
    public VNode render(MapUiModel model) {
        return Screen.each(screen -> window(model, screen));
    }

    /** The whole menu as it is on a screen of the given class. */
    VNode window(MapUiModel model, Screen screen) {
        return model.mode() == MapUiModel.ViewMode.BROWSER
                ? view.browser(model, screen, session)
                : view.details(model, screen, session,
                        findMindustryMap(model.selectedMapId(), model.resolvedDetails()), eventCreator != null);
    }

    // ==================================================================
    // Event Parsing
    // ==================================================================

    private static final ActionRouter<MapUiEvent> ACTIONS = ActionRouter.<MapUiEvent>create()
            .onResult("action:search", result -> new MapUiEvent.SearchChanged(result.getString("field_search", "")))
            .on("action:page:prev", MapUiEvent.PrevPage::new)
            .on("action:page:next", MapUiEvent.NextPage::new)
            .prefix("action:select_map:", MapUiEvent.OpenMapDetails::new)
            .on("action:back_to_list", MapUiEvent.BackToBrowser::new)
            .on("action:like", () -> new MapUiEvent.ToggleReputation(true))
            .on("action:dislike", () -> new MapUiEvent.ToggleReputation(false))
            .on("action:rtv", MapUiEvent.TriggerRtv::new)
            .on("action:admin_rtv", MapUiEvent.AdminForceRtvClick::new)
            .on("action:admin_rtv_cancel", MapUiEvent.AdminCancelForceRtv::new)
            .on("action:create_event", MapUiEvent.CreateEvent::new)
            .on("action:close", MapUiEvent.Close::new);

    @Override
    public MapUiEvent parseEvent(MenuResult result) {
        return ACTIONS.parse(result);
    }

    /** The player closed the dialog: it no longer follows the vote of the map it showed. */
    @Override
    public void closed(MapUiModel model) {
        observerService.unregisterViewing(model.playerUuid());
    }

    // ==================================================================
    // State Builders & Helpers
    // ==================================================================

    public MapUiModel createInitialBrowserModel(int initialPage) {
        String uuid = session.player != null ? session.player.uuid() : "";
        boolean admin = session.has(PermissionNodes.MAPS_FORCE_RTV);

        MapUiModel base = new MapUiModel(
                MapUiModel.ViewMode.BROWSER,
                uuid,
                admin,
                "",
                initialPage,
                1,
                List.of(),
                0,
                "", "", "", "", 0, 0, "", false,
                0, 0, "", "", "", "",
                0, 0.0, 0.0, 0, 0, 0, null,
                false, null,
                false, 0, 0, 0,
                false, 0L,
                null
        );
        return filterAndPaginate(base, initialPage);
    }

    public MapUiModel createInitialDetailsModel(MapData mapData) {
        String uuid = session.player != null ? session.player.uuid() : "";
        boolean admin = session.has(PermissionNodes.MAPS_FORCE_RTV);

        Map mindustryMap = mapService.findPersistedMap(mapData);
        String mapId = mindustryMap != null
                ? (mindustryMap.file != null ? mindustryMap.file.name() : mindustryMap.plainName())
                : (mapData != null && mapData.id != null ? mapData.id.toHexString() : "");

        MapUiModel base = new MapUiModel(
                MapUiModel.ViewMode.DETAILS,
                uuid,
                admin,
                "",
                1,
                1,
                List.of(),
                0,
                mapId,
                "", "", "", 0, 0, "", false,
                0, 0, "", "", "", "",
                0, 0.0, 0.0, 0, 0, 0, null,
                false, null,
                false, 0, 0, 0,
                false, 0L,
                mapData
        );
        return loadDetailsModel(base, mapId, mapData);
    }

    public MapUiModel filterAndPaginate(MapUiModel model, int targetPage) {
        List<MapUiModel.MapSummary> all = loadAllMapSummaries();
        String q = model.searchQuery() == null ? "" : model.searchQuery().trim().toLowerCase();

        List<MapUiModel.MapSummary> filtered = all.stream()
                .filter(m -> q.isEmpty()
                        || m.name().toLowerCase().contains(q)
                        || m.author().toLowerCase().contains(q))
                .toList();

        int pageSize = mapsPerPage();
        int totalPages = Math.max(1, (int) Math.ceil((double) filtered.size() / pageSize));
        int page = Math.clamp(targetPage, 1, totalPages);

        int fromIndex = (page - 1) * pageSize;
        int toIndex = Math.min(fromIndex + pageSize, filtered.size());
        List<MapUiModel.MapSummary> pageItems = fromIndex < filtered.size()
                ? filtered.subList(fromIndex, toIndex)
                : List.of();

        return model.withPagination(page, totalPages, pageItems, all.size());
    }

    /** Refreshes the summaries of every map; the browser shows them once they are back. */
    public Effect<MapUiEvent> loadSummaries() {
        return dialog -> {
            summaryCache.refresh().whenComplete((rows, error) ->
                    MainThreadDispatcher.mindustry().execute(() -> {
                        if (error != null) {
                            PLog.warn("Map summaries refresh failed: @", error.toString());
                            return;
                        }
                        dialog.dispatch(new MapUiEvent.SummariesReady());
                    }));
        };
    }

    public int mapsPerPage() {
        if (session.secretsConfig != null && session.secretsConfig.pagination != null) {
            return Math.max(1, session.secretsConfig.pagination.mapsPerPage);
        }
        return MAPS_PER_PAGE;
    }

    private List<MapUiModel.MapSummary> cachedMapSummaries;

    private List<MapUiModel.MapSummary> loadAllMapSummaries() {
        if (cachedMapSummaries != null) {
            return cachedMapSummaries;
        }

        List<MapUiModel.MapSummary> list = new ArrayList<>();
        var available = mapService.getAvailableMaps();
        if (available == null) return list;
        String currentMapFile = state.map != null && state.map.file != null ? state.map.file.name() : "";

        // Single batch fetch of all map stats from repository
        var allData = summaryCache.snapshot();

        for (Map m : available) {
            String id = m.file != null ? m.file.name() : m.plainName();
            String mode = state.rules != null ? state.rules.mode().name() : "survival";
            var matches = allData.stream().filter(row -> mode.equalsIgnoreCase(row.mode())
                    && row.fileName() != null && id.equalsIgnoreCase(row.fileName())).toList();
            if (matches.isEmpty()) {
                matches = allData.stream().filter(row -> mode.equalsIgnoreCase(row.mode())
                        && m.plainName().equalsIgnoreCase(Strings.stripColors(row.name() == null ? "" : row.name()))
                        && m.plainAuthor().equalsIgnoreCase(Strings.stripColors(row.author() == null ? "" : row.author()))).toList();
            }
            var data = matches.size() == 1 ? matches.getFirst() : null;
            boolean isCur = m.file != null && m.file.name().equalsIgnoreCase(currentMapFile);
            int likes = data != null ? data.likes() : 0;
            int dislikes = data != null ? data.dislikes() : 0;
            list.add(new MapUiModel.MapSummary(
                    id,
                    m.plainName(),
                    m.author(),
                    m.width,
                    m.height,
                    likes,
                    dislikes,
                    isCur
            ));
        }
        this.cachedMapSummaries = list;
        return list;
    }

    private MapUiModel loadDetailsModel(MapUiModel current, String mapId) {
        return loadDetailsModel(current, mapId, null);
    }

    private MapUiModel loadDetailsModel(MapUiModel current, String mapId, MapData preloadedData) {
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

        String canonicalMapId = mindustryMap != null
                ? (mindustryMap.file != null ? mindustryMap.file.name() : mindustryMap.plainName())
                : (data != null && data.id != null ? data.id.toHexString() : mapId);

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

    /** Streams the preview of {@code mapId} to the player and shows it once it has arrived. */
    public Effect<MapUiEvent> loadPreview(String mapId) {
        return dialog -> {
            if (session.player == null) return;
            Map mindustryMap = findMindustryMap(mapId);
            if (mindustryMap == null) return;

            BiConsumer<String, Throwable> deliver = (region, error) ->
                    MainThreadDispatcher.mindustry().execute(() ->
                            dialog.dispatch(region != null ? new MapUiEvent.PreviewReady(mapId, region)
                                    : new MapUiEvent.PreviewFailed(mapId)));
            String cached = previewService.getCachedRegionName(mindustryMap);
            if (cached != null) {
                deliver.accept(cached, null);
            } else {
                previewService.requestPreview(session.player, mindustryMap, deliver);
            }
        };
    }

    private boolean isSameMap(String id1, String id2) {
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

    /** Reads what storage holds on {@code mapId}; the details view fills in once it is back. */
    private Effect<MapUiEvent> loadDetails(String mapId) {
        return dialog -> resolveMapData(mapId).whenComplete((data, error) ->
                MainThreadDispatcher.mindustry().execute(() -> {
                    if (error == null && data != null) {
                        dialog.dispatch(new MapUiEvent.DetailsReady(mapId, data));
                    } else if (findMindustryMap(mapId) == null) {
                        dialog.dispatch(new MapUiEvent.DetailsFailed(mapId));
                    }
                }));
    }

    CompletionStage<MapData> resolveMapData(String mapId) {
        if (mapId == null || mapId.isBlank()) {
            return CompletableFuture.completedFuture(null);
        }
        if (ObjectId.isValid(mapId)) {
            return mapDataRepository.findByIdAsync(new org.bson.types.ObjectId(mapId));
        }

        Map mindustryMap = findMindustryMap(mapId);
        String mode = (state.rules != null && state.rules.mode() != null)
                ? state.rules.mode().name()
                : "survival";

        if (mindustryMap != null) {
            String fileName = mindustryMap.file != null ? mindustryMap.file.name() : mapId;
            var file = mindustryMap.file;
            return mapDataRepository.findExistingAsync(mindustryMap.plainName(), fileName, mindustryMap.author(), mode)
                    .thenApply(existingData -> {
                        MapData data = existingData != null
                                ? existingData
                                : new MapData(mindustryMap.plainName(), fileName, mindustryMap.author(), mode);
                        if (data.id == null) {
                            data.id = new org.bson.types.ObjectId();
                        }
                        if (data.contentHash == null && file != null && !mapDataRepository.isReadOnly()) {
                            var id = data.id;
                            hashService.hashAsync(file::read)
                                    .thenCompose(hash -> mapDataRepository.updateMapContentHashAsync(id, fileName, hash))
                                    .whenComplete((updated, error) -> {
                                        if (error != null) PLog.warn("Map hash failed for @: @", fileName, error.toString());
                                    });
                        }
                        return data;
                    });
        }
        return CompletableFuture.completedFuture(null);
    }

    private Map findMindustryMap(String mapId) {
        return findMindustryMap(mapId, null);
    }

    private Map findMindustryMap(String mapId, MapData details) {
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
