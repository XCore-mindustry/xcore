package org.xcore.plugin.ui.menu;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import mindustry.game.Team;
import mindustry.gen.Groups;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.MapDataRepository;
import org.xcore.plugin.model.MapData;
import org.xcore.plugin.service.MapService;
import org.xcore.plugin.service.map.MapCatalogService;
import org.xcore.plugin.service.map.MapReputationService;
import org.xcore.plugin.vote.SkipVoteService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.ui.MenuService;

import static com.ospx.flubundle.Bundle.args;

@Singleton
public class MapMenu extends Menu {

    private final MapDataRepository mapDataRepository;
    private final MapService mapService;
    private final SkipVoteService skipVotes;
    private final MapReputationService reputation;
    private final MapCatalogService catalog;
    private final EventMenu eventMenu;
    private final MenuService menuService;
    private final TomlXcoreConfig config;
    private final org.xcore.plugin.service.map.MapPreviewService mapPreviewService;
    private final org.xcore.plugin.service.map.MapVoteObserverService mapVoteObserverService;

    private final org.xcore.plugin.service.map.MapContentHashService hashService;
    private final org.xcore.plugin.service.map.MapSummaryCache summaryCache;
    private final org.xcore.plugin.ui.menu.map.MapUiView view;

    @Inject
    public MapMenu(TomlXcoreConfig config, TomlSecretsConfig secretsConfig, SessionService sessionService,
                   MapDataRepository mapDataRepository,
                   MapService mapService, SkipVoteService skipVotes, MapReputationService reputation,
                   MapCatalogService catalog, EventMenu eventMenu, MenuService menuService,
                   org.xcore.plugin.service.map.MapPreviewService mapPreviewService,
                   org.xcore.plugin.service.map.MapVoteObserverService mapVoteObserverService,
                   org.xcore.plugin.service.map.MapContentHashService hashService,
                   org.xcore.plugin.service.map.MapSummaryCache summaryCache,
                   org.xcore.plugin.ui.menu.map.MapUiView view) {
        super(secretsConfig, sessionService);
        this.view = view;
        this.summaryCache = summaryCache;
        this.hashService = hashService;
        this.config = config;
        this.mapDataRepository = mapDataRepository;
        this.mapService = mapService;
        this.skipVotes = skipVotes;
        this.reputation = reputation;
        this.catalog = catalog;
        this.eventMenu = eventMenu;
        this.menuService = menuService;
        this.mapPreviewService = mapPreviewService;
        this.mapVoteObserverService = mapVoteObserverService;
    }

    public void map(String uuid, MapData m) {
        Session session = sessionService.get(uuid);
        if (session == null || session.data == null) return;
        openMapDetailsUi(session, m);
    }

    public void maps(String uuid, int page) {
        Session session = sessionService.get(uuid);
        if (session == null || session.data == null) return;
        session.clear();
        var availableMaps = mapService.getAvailableMaps();
        if (availableMaps.isEmpty()) {
            session.locale().send("empty");
            return;
        }
        openMapBrowserUi(session, page);
    }

    public void openMapBrowserUi(Session session, int page) {
        if (session == null || session.player == null) return;
        session.clear();

        var controller = controller(session);
        var initialModel = controller.createInitialBrowserModel(page);
        var dialog = menuService.openUi(session, controller, initialModel, true);
        if (dialog != null) {
            dialog.run("summaries", controller.loadSummaries());
        }
    }

    public void openMapDetailsUi(Session session, MapData m) {
        if (session == null || session.player == null) return;
        session.clear();

        var controller = controller(session);
        var initialModel = controller.createInitialDetailsModel(m);
        var dialog = menuService.openUi(session, controller, initialModel, true);
        mapVoteObserverService.registerViewing(session.player.uuid(), initialModel.selectedMapId());
        if (dialog != null) {
            dialog.run(org.xcore.plugin.ui.menu.map.MapUiController.PREVIEW, controller.loadPreview(initialModel.selectedMapId()));
        }
    }

    /** The maps menu of {@code session}; on the events server a map can be given an event from it. */
    private org.xcore.plugin.ui.menu.map.MapUiController controller(Session session) {
        var controller = new org.xcore.plugin.ui.menu.map.MapUiController(mapService, skipVotes, reputation, mapDataRepository, mapPreviewService, mapVoteObserverService, hashService, summaryCache, view, session);
        if (config.server != null && "event".equals(config.server.name)) {
            controller.offerEvent(map -> eventMenu.createStart(getUuid(session), map));
        }
        return controller;
    }

    public void showGameOverMenu(MapData current, MapData next, Team winner) {
        showGameOverMenu(current, next, winner, next == null ? null : mapService.findPersistedMap(next));
    }

    public void showGameOverMenu(MapData current, MapData next, Team winner, mindustry.maps.Map nextMap) {
        // The installed map first: its record may still carry the name of an earlier file version.
        String nextName = nextMap != null ? nextMap.plainName() : next != null ? next.name : "Unknown";
        String nextAuthor = nextMap != null ? nextMap.author() : next != null ? next.author : "Unknown";
        String currentId = current != null && current.id != null ? current.id.toString() : null;

        Groups.player.each(player -> {
            Session session = sessionService.get(player.uuid());
            if (session == null || session.data == null) return;
            session.clear();

            Boolean currentVote = (currentId != null && session.data.mapVotes != null)
                    ? session.data.mapVotes.get(currentId)
                    : null;
            String likeButtonText = Boolean.TRUE.equals(currentVote)
                    ? session.locale().t("map-vote-like-selected")
                    : session.locale().t("map-vote-like");
            String dislikeButtonText = Boolean.FALSE.equals(currentVote)
                    ? session.locale().t("map-vote-dislike-selected")
                    : session.locale().t("map-vote-dislike");

            String creator = org.xcore.plugin.ui.menu.map.MapUploadText.creator(session.locale(), catalog.discordUploadFor(nextMap));
            var builder = session.builder().title("map-vote-title")
                    .rawContent(session.locale().t("map-vote-content", args(
                            "mapName", nextName,
                            "author", nextAuthor,
                            "seconds", 10
                    )) + (creator.isBlank() ? "" : "\n\n" + creator));

            if (current != null) {
                builder.addButtonText(likeButtonText, () -> reputation.handleReputation(player, true, false, current))
                       .addButtonText(dislikeButtonText, () -> reputation.handleReputation(player, false, false, current))
                       .end();
            }

            if (current != null) {
                builder.addButtonKey("current-map", () -> map(player.uuid(), current));
            }
            if (next != null) {
                builder.addButtonKey("next-map", () -> map(player.uuid(), next));
            }
            if (current != null || next != null) {
                builder.end();
            }
            builder.addNavigationRow().show();
        });
    }
}
