package org.xcore.plugin.ui.menu;

import arc.util.Log;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.inject.Provider;
import jakarta.inject.Singleton;
import mindustry.Vars;
import mindustry.game.Gamemode;
import mindustry.gen.Player;
import mindustry.maps.Map;
import org.bson.types.ObjectId;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.model.EventData;
import org.xcore.plugin.model.MapData;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.service.EventEditorService;
import org.xcore.plugin.service.EventEditorService.Draft;
import org.xcore.plugin.service.EventEditorService.Editor;
import org.xcore.plugin.service.EventEditorService.MapChoice;
import org.xcore.plugin.service.EventEditorService.SaveResult;
import org.xcore.plugin.service.EventService;
import org.xcore.plugin.service.EventViewService;
import org.xcore.plugin.service.MapService;
import org.xcore.plugin.service.map.MapPreviewService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.ui.MenuService;
import org.xcore.plugin.ui.menu.event.EventBrowseView;
import org.xcore.plugin.ui.menu.event.EventEditorView;
import org.xcore.plugin.ui.menu.event.EventUiController;
import org.xcore.plugin.ui.menu.event.EventUiModel.Catalog;
import org.xcore.plugin.ui.menu.event.EventUiModel.Tab;
import org.xcore.plugin.ui.menu.event.EventUiModel.Viewer;
import org.xcore.plugin.ui.menu.event.EventUiModel.VoteState;
import org.xcore.plugin.vote.VoteEvent;
import org.xcore.plugin.vote.VoteService;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.function.BiConsumer;

/**
 * Entry point of the events menu ({@code /event}, {@code /events}), and what that menu asks of
 * the server: the events and their votes, the maps an event can be given, the save of an event.
 */
@Singleton
public class EventMenu extends Menu {

    private final MapService mapService;
    private final EventService eventService;
    private final EventEditorService eventEditorService;
    private final EventViewService eventViewService;
    private final VoteService voteService;
    private final Provider<MapMenu> mapMenu;
    private final MapPreviewService mapPreviewService;
    private final MenuService menuService;
    private final Async async;
    private final Clock clock;
    private final EventBrowseView browseView;
    private final EventEditorView editorView;

    /** {@code clock} is in the server's own zone: the times of an event are the ones its staff plans by. */
    @Inject
    public EventMenu(TomlSecretsConfig secretsConfig, SessionService sessionService,
                     MapService mapService, EventService eventService, EventEditorService eventEditorService,
                     EventViewService eventViewService, VoteService voteService, Provider<MapMenu> mapMenu,
                     MapPreviewService mapPreviewService, MenuService menuService, Async async,
                     @Named("serverZone") Clock clock, EventBrowseView browseView, EventEditorView editorView) {
        super(secretsConfig, sessionService);
        this.mapService = mapService;
        this.eventService = eventService;
        this.eventEditorService = eventEditorService;
        this.eventViewService = eventViewService;
        this.voteService = voteService;
        this.mapMenu = mapMenu;
        this.mapPreviewService = mapPreviewService;
        this.menuService = menuService;
        this.async = async;
        this.clock = clock;
        this.browseView = browseView;
        this.editorView = editorView;
    }

    /** {@code /event}: the events to come, with the one that runs and the vote for another above them. */
    public void main(String uuid) {
        events(uuid, 1);
    }

    /** {@code /events}: the list on {@code page}, opened once that page has been read off the game thread. */
    public void events(String uuid, int page) {
        Session session = sessionService.get(uuid);
        if (session == null || session.data == null || session.player == null) return;
        session.clear();

        EventUiController controller = controller(session);
        Viewer viewer = EventUiController.viewer(session);
        long requested = session.nextUiVersion();
        async.supply(() -> controller.fetch(Tab.UPCOMING, page, viewer)).thenMain((catalog, error) -> {
            if (session.uiVersion() != requested || sessionService.get(uuid) != session) {
                return; // The player opened something else or left while this was loading.
            }
            if (error != null || catalog == null) {
                Log.err("Failed to load the events for " + uuid, error);
                if (session.locale() != null) {
                    session.locale().send("event-ui-load-failed");
                }
                return;
            }
            menuService.openUi(session, controller, controller.model(viewer, catalog), true);
        });
    }

    /**
     * The editor of a new event.
     *
     * @param map the map the event is for; {@code null} leaves it to be picked
     */
    public void createStart(String uuid, @Nullable MapData map) {
        Session session = sessionService.get(uuid);
        if (session == null || session.data == null || session.player == null) return;
        session.clear();

        EventUiController controller = controller(session);
        menuService.openUi(session, controller,
                controller.creating(EventUiController.viewer(session), map == null ? null : MapChoice.of(map)), true);
    }

    EventUiController controller(Session session) {
        return new EventUiController(this, async, session, clock, browseView, editorView);
    }

    // =========================================================================
    // What the menu asks of the server. The calls marked blocking read or write
    // storage and are made off the game thread; the rest belong to the game thread.
    // =========================================================================

    /**
     * An event as storage has it.
     *
     * @param map    {@code null} when the event has no map or its record is gone
     * @param author the author's name, empty when unknown
     */
    public record Stored(EventData event, @Nullable MapData map, String author) {
    }

    /** Blocking. A page of {@code tab} as {@code viewer} sees it, with the event that is running. */
    public Catalog catalog(Tab tab, int page, Viewer viewer) {
        EventData active = eventViewService.activeEvent();
        if (tab == Tab.MINE && viewer.id() == null) {
            // A player not stored yet has written nothing; a search by no author would find the events without one.
            return new Catalog(tab, 1, 1, 0, List.of(), active);
        }
        var found = eventViewService.page(page, secretsConfig.pagination.eventsPerPage, tab.listing(), viewer.id());
        return new Catalog(tab, found.page(), found.totalPages(), found.total(), found.events(), active);
    }

    /** Comes back {@code null} when there is no such event any more. */
    public CompletionStage<@Nullable Stored> event(ObjectId id) {
        return eventViewService.details(id).thenApply(details -> details.event() == null ? null
                : new Stored(details.event(), details.map(), name(details.author())));
    }

    private static String name(@Nullable PlayerData author) {
        if (author == null) return "";
        if (author.customNickname != null && !author.customNickname.isBlank()) return author.customNickname;
        return author.nickname != null ? author.nickname : "";
    }

    /** Blocking. */
    public SaveResult save(Draft draft, Editor editor, String fallbackName) {
        return eventEditorService.save(draft, editor, fallbackName);
    }

    /** Blocking. Ends the event that is running. */
    public void finishActiveEvent() {
        eventService.finishActiveEvent();
    }

    public VoteState votes() {
        if (!voteService.isVoting()) {
            return VoteState.NONE;
        }
        if (voteService.getCurrentSession() instanceof VoteEvent vote && vote.target != null) {
            EventData target = vote.target;
            return new VoteState(true, target.id == null ? null : target.id.toHexString(),
                    target.name == null ? "" : target.name, vote.votes(), vote.votesRequired());
        }
        return new VoteState(true, null, "", 0, 0);
    }

    /** The event being voted for, {@code null} when no such vote is on. */
    public @Nullable EventData votedEvent() {
        return voteService.getCurrentSession() instanceof VoteEvent vote ? vote.target : null;
    }

    /** Starts the vote for {@code event}; {@code forced} starts the event itself. */
    public void startVote(Player player, EventData event, boolean forced) {
        eventService.startVoteSession(player, event, forced);
    }

    /** Ends the vote for an event, if one is on. */
    public void stopVote() {
        if (voteService.getCurrentSession() instanceof VoteEvent) {
            voteService.endVote();
        }
    }

    /** Counts the player's vote on {@code event}; says whether it changed anything. */
    public boolean rate(Player player, boolean like, EventData event) {
        return eventService.handleReputation(player, like, event);
    }

    /** The maps an event can be given, as the server has them now. */
    public List<MapChoice> maps() {
        Gamemode mode = Vars.state != null && Vars.state.rules != null ? Vars.state.rules.mode() : Gamemode.survival;
        List<MapChoice> choices = new ArrayList<>();
        for (Map map : mapService.getAvailableMaps()) {
            choices.add(new MapChoice(null, map.plainName(), map.file == null ? "" : map.file.name(), map.author(),
                    mode.name()));
        }
        return choices;
    }

    /** Opens the menu of {@code map} in place of this one. */
    public void openMap(Session session, MapData map) {
        if (session.data != null) {
            mapMenu.get().map(session.data.uuid, map);
        }
    }

    /** The texture of the map's picture if the client already has it, {@code null} otherwise. */
    public @Nullable String cachedPreview(MapData map) {
        Map file = mapService.findPersistedMap(map);
        return file == null ? null : mapPreviewService.getCachedRegionName(file);
    }

    /** Sends the map's picture to the player; {@code done} gets its texture, or an error. */
    public void requestPreview(Player player, MapData map, BiConsumer<String, Throwable> done) {
        Map file = mapService.findPersistedMap(map);
        if (file == null) {
            done.accept(null, new IllegalStateException("The map is not among the maps of this server"));
            return;
        }
        mapPreviewService.requestPreview(player, file, done);
    }
}
