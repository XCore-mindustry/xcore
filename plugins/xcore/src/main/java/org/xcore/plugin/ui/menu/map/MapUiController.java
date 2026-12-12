package org.xcore.plugin.ui.menu.map;

import arc.util.Strings;
import mindustry.maps.Map;
import mindustry.ui.builder.MenuResult;
import org.bson.types.ObjectId;
import org.jspecify.annotations.Nullable;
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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import static mindustry.Vars.state;

/**
 * Coordinates the maps menu of one player: the list, the page of a map with its preview and
 * stored numbers, the votes on it and the vote to play it. {@link MapUiView} draws it.
 */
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
    private final MapDetails mapDetails;

    /** Opens the editor of a new event for a map; {@code null} on a server that holds no events. */
    private Consumer<MapData> eventCreator;

    public MapUiController(MapService mapService, SkipVoteService skipVotes, MapReputationService reputation,
                           MapDataRepository mapDataRepository, MapPreviewService previewService,
                           MapVoteObserverService observerService, MapContentHashService hashService,
                           MapSummaryCache summaryCache, MapUiView view, Session session) {
        this.mapService = mapService;
        this.skipVotes = skipVotes;
        this.reputation = reputation;
        this.mapDataRepository = mapDataRepository;
        this.previewService = previewService;
        this.observerService = observerService;
        this.hashService = hashService;
        this.summaryCache = summaryCache;
        this.view = view;
        this.session = session;
        this.mapDetails = new MapDetails(mapService, previewService, session);
    }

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
                if (model.mode() != MapUiModel.ViewMode.DETAILS || !mapDetails.isSameMap(mapId, model.selectedMapId())) {
                    yield UpdateResult.of(model);
                }
                yield UpdateResult.rerender(mapDetails.build(model, model.selectedMapId(), data));
            }
            case MapUiEvent.DetailsFailed(var mapId) -> {
                if (model.mode() == MapUiModel.ViewMode.DETAILS
                        && mapDetails.isSameMap(mapId, model.selectedMapId())) {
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
            case MapUiEvent.SearchChanged(var query) -> showPage(model.withSearchQuery(query), 1);
            case MapUiEvent.NextPage() -> showPage(model, model.page() + 1);
            case MapUiEvent.PrevPage() -> showPage(model, model.page() - 1);

            // --- Navigation: Browser -> Details ---
            case MapUiEvent.OpenMapDetails(var mapId) -> {
                MapUiModel details = mapDetails.build(model, mapId);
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
            case MapUiEvent.PreviewReady(var mapId, var region) -> showPreview(model, mapId, region);
            case MapUiEvent.PreviewFailed(var mapId) -> showPreview(model, mapId, null);

            // --- Optimistic Reputation (Like / Dislike) ---
            case MapUiEvent.ToggleReputation(boolean like) -> {
                MapData mapData = model.resolvedDetails();
                if (mapData == null) {
                    yield UpdateResult.of(model);
                }

                Boolean current = model.playerVote();
                boolean isRevoking = (current != null && current == like);
                Boolean next = isRevoking ? null : like;

                int likeDelta = (Boolean.TRUE.equals(next) ? 1 : 0) - (Boolean.TRUE.equals(current) ? 1 : 0);
                int dislikeDelta = (Boolean.FALSE.equals(next) ? 1 : 0) - (Boolean.FALSE.equals(current) ? 1 : 0);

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
                if (!mapDetails.isSameMap(mapId, model.selectedMapId())) yield UpdateResult.of(model);
                yield UpdateResult.patch(model.withRtvStatus(true, votes, req, remainingSec), Screen.slots(SLOT_RTV));
            }
            case MapUiEvent.RtvVoteEnded() ->
                UpdateResult.patch(model.withRtvStatus(false, 0, 0, 0), Screen.slots(SLOT_RTV));

            // --- Player Trigger RTV ---
            case MapUiEvent.TriggerRtv() -> {
                startRtv(model, false);
                yield UpdateResult.patch(model.withRtvStatus(true, 1, 1, 30), Screen.slots(SLOT_RTV));
            }

            // --- Admin Force RTV (2-Click Confirmed) ---
            case MapUiEvent.AdminForceRtvClick() -> {
                if (!model.isAdmin() || !session.allowed(PermissionNodes.MAPS_FORCE_RTV)) {
                    yield UpdateResult.of(model);
                }
                long now = System.currentTimeMillis();
                if (model.adminForceConfirming() && now < model.adminConfirmExpireMillis()) {
                    startRtv(model, true);
                    yield UpdateResult.close(model);
                } else {
                    MapUiModel confirming = model.withAdminConfirm(true, now + 3000L);
                    yield UpdateResult.patch(confirming, Screen.slots(SLOT_RTV));
                }
            }

            // --- Event for the map ---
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
                        mapDetails.findMindustryMap(model.selectedMapId(), model.resolvedDetails()), eventCreator != null);
    }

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
            .on("action:create_event", MapUiEvent.CreateEvent::new)
            .on("action:close", MapUiEvent.Close::new);

    @Override
    public MapUiEvent parseEvent(MenuResult result) {
        return ACTIONS.parse(result);
    }

    private UpdateResult<MapUiModel> showPage(MapUiModel model, int page) {
        return UpdateResult.patch(filterAndPaginate(model, page), Screen.slots(SLOT_MAP_TABLE));
    }

    private UpdateResult<MapUiModel> showPreview(MapUiModel model, String mapId, @Nullable String region) {
        if (!mapDetails.isSameMap(mapId, model.selectedMapId())) return UpdateResult.of(model);
        return UpdateResult.patch(model.withPreview(region, false), Screen.slots(SLOT_PREVIEW));
    }

    /** Starts the vote to play the map on screen; {@code force} changes the map without one. */
    private void startRtv(MapUiModel model, boolean force) {
        Map mindustryMap = mapDetails.findMindustryMap(model.selectedMapId(), model.resolvedDetails());
        if (mindustryMap != null && session.player != null) {
            skipVotes.startRtvSession(session.player, mindustryMap, true, force);
        }
    }

    /** The player closed the dialog: it no longer follows the vote of the map it showed. */
    @Override
    public void closed(MapUiModel model) {
        observerService.unregisterViewing(model.playerUuid());
    }

    public MapUiModel createInitialBrowserModel(int initialPage) {
        return filterAndPaginate(blank(MapUiModel.ViewMode.BROWSER, initialPage, "", null), initialPage);
    }

    public MapUiModel createInitialDetailsModel(MapData mapData) {
        Map mindustryMap = mapService.findPersistedMap(mapData);
        String mapId = MapDetails.idOf(mindustryMap, mapData, "");
        return mapDetails.build(blank(MapUiModel.ViewMode.DETAILS, 1, mapId, mapData), mapId, mapData);
    }

    /** The dialog of this player before anything is loaded into it. */
    private MapUiModel blank(MapUiModel.ViewMode mode, int page, String mapId, @Nullable MapData mapData) {
        return new MapUiModel(
                mode,
                session.player != null ? session.player.uuid() : "",
                session.has(PermissionNodes.MAPS_FORCE_RTV),
                "",
                page,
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

    /** Streams the preview of {@code mapId} to the player and shows it once it has arrived. */
    public Effect<MapUiEvent> loadPreview(String mapId) {
        return dialog -> {
            if (session.player == null) return;
            Map mindustryMap = mapDetails.findMindustryMap(mapId);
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

    /** Reads what storage holds on {@code mapId}; the details view fills in once it is back. */
    private Effect<MapUiEvent> loadDetails(String mapId) {
        return dialog -> resolveMapData(mapId).whenComplete((data, error) ->
                MainThreadDispatcher.mindustry().execute(() -> {
                    if (error == null && data != null) {
                        dialog.dispatch(new MapUiEvent.DetailsReady(mapId, data));
                    } else if (mapDetails.findMindustryMap(mapId) == null) {
                        dialog.dispatch(new MapUiEvent.DetailsFailed(mapId));
                    }
                }));
    }

    CompletionStage<MapData> resolveMapData(String mapId) {
        if (mapId == null || mapId.isBlank()) {
            return CompletableFuture.completedFuture(null);
        }
        if (ObjectId.isValid(mapId)) {
            return mapDataRepository.findByIdAsync(new ObjectId(mapId));
        }

        Map mindustryMap = mapDetails.findMindustryMap(mapId);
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
                            data.id = new ObjectId();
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
}
