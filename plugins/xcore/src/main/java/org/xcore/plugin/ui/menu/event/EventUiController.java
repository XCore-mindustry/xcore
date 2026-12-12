package org.xcore.plugin.ui.menu.event;

import arc.util.Log;
import arc.util.Strings;
import mindustry.gen.Iconc;
import mindustry.ui.builder.MenuResult;
import org.bson.types.ObjectId;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.model.EventData;
import org.xcore.plugin.model.MapData;
import org.xcore.plugin.permission.PermissionNodes;
import org.xcore.plugin.service.EventEditorService;
import org.xcore.plugin.service.EventEditorService.Draft;
import org.xcore.plugin.service.EventEditorService.MapChoice;
import org.xcore.plugin.service.EventEditorService.Problem;
import org.xcore.plugin.service.EventEditorService.SaveResult;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.ui.kit.Screen;
import org.xcore.plugin.ui.menu.EventMenu;
import org.xcore.plugin.ui.menu.event.EventUiModel.Catalog;
import org.xcore.plugin.ui.menu.event.EventUiModel.Confirm;
import org.xcore.plugin.ui.menu.event.EventUiModel.Details;
import org.xcore.plugin.ui.menu.event.EventUiModel.Editing;
import org.xcore.plugin.ui.menu.event.EventUiModel.Tab;
import org.xcore.plugin.ui.menu.event.EventUiModel.View;
import org.xcore.plugin.ui.menu.event.EventUiModel.Viewer;
import org.xcore.plugin.ui.menu.event.EventUiModel.VoteState;
import org.xcore.ui.VNode;
import org.xcore.ui.runtime.ControllerContext;
import org.xcore.ui.runtime.Dispatcher;
import org.xcore.ui.runtime.Effect;
import org.xcore.ui.runtime.SlotKey;
import org.xcore.ui.runtime.UiController;
import org.xcore.ui.runtime.UpdateResult;

import java.time.Clock;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.Supplier;

import static org.xcore.plugin.ui.kit.Texts.locale;
import static org.xcore.plugin.ui.kit.Texts.t;

/**
 * Coordinates the event catalog, details and editor, laid out once per {@link Screen}.
 *
 * <p>Storage is read and written off the game thread; what it answers comes back as an event.
 * The buttons carry positions in the model, never an id.
 */
public class EventUiController implements UiController<EventUiModel, EventUiEvent> {

    public static final SlotKey<Object> SLOT_NOW = SlotKey.of("slot_event_now");
    public static final SlotKey<Object> SLOT_LIST = SlotKey.of("slot_event_list");
    public static final SlotKey<Object> SLOT_PAGER = SlotKey.of("slot_event_pager");
    public static final SlotKey<Object> SLOT_PREVIEW = SlotKey.of("slot_event_preview");
    public static final SlotKey<Object> SLOT_RATING = SlotKey.of("slot_event_rating");
    public static final SlotKey<Object> SLOT_LAUNCH = SlotKey.of("slot_event_launch");
    public static final SlotKey<Object> SLOT_FLAGS = SlotKey.of("slot_event_flags");
    public static final SlotKey<Object> SLOT_MAPS = SlotKey.of("slot_event_maps");
    public static final SlotKey<Object> SLOT_MAPS_PAGER = SlotKey.of("slot_event_maps_pager");
    public static final SlotKey<Object> SLOT_TIME = SlotKey.of("slot_event_time");

    private final EventMenu backend;
    private final Async async;
    private final Session session;
    private final EventBrowseView browseView;
    private final EventEditorView editorView;
    private final EventEditorController editor;
    /**
     * The key of everything this dialog asks of storage: only the latest answer may change it, and
     * a screen the player moves on to supersedes what the one they left was waiting for.
     */
    static final String LOAD = "load";
    private static final String PREVIEW = "preview";
    /** Supersedes the loads still under way, for a screen that needs none of them. */
    private static final Effect<EventUiEvent> ABANDON = dialog -> {
    };

    public EventUiController(EventMenu backend, Async async, Session session, Clock clock,
                             EventBrowseView browseView, EventEditorView editorView) {
        this.backend = backend;
        this.async = async;
        this.session = session;
        this.browseView = browseView;
        this.editorView = editorView;
        this.editor = new EventEditorController(backend, async, session, clock, editorView);
    }

    // Opening

    /** What {@code session} may do, as the buttons are drawn by. */
    public static Viewer viewer(Session session) {
        if (session.data == null) {
            return Viewer.GUEST;
        }
        return new Viewer(session.data.id,
                session.has(PermissionNodes.EVENTS_STOP),
                session.has(PermissionNodes.VOTES_CANCEL),
                session.has(PermissionNodes.EVENTS_FORCE_VOTE),
                session.has(PermissionNodes.EVENTS_CREATE_MAJOR),
                session.has(PermissionNodes.EVENTS_EDIT_OTHERS));
    }

    /** Blocking. The page the menu opens on. */
    public Catalog fetch(Tab tab, int page, Viewer viewer) {
        return backend.catalog(tab, page, viewer);
    }

    /** The menu on a page of the list. */
    public EventUiModel model(Viewer viewer, Catalog catalog) {
        return EventUiModel.opening(viewer, catalog.tab()).withCatalog(catalog).withVote(backend.votes());
    }

    public EventUiModel creating(Viewer viewer, @Nullable MapChoice map) {
        return editor.creating(viewer, map);
    }

    // Loading

    private Effect<EventUiEvent> list(Tab tab, int page, Viewer viewer) {
        return dialog -> async.supply(() -> backend.catalog(tab, page, viewer)).thenMain((catalog, error) -> {
            if (error != null) {
                Log.err("Failed to load the events of tab " + tab, error);
            }
            dialog.dispatch(error == null && catalog != null
                    ? new EventUiEvent.ListLoaded(catalog) : new EventUiEvent.LoadFailed());
        });
    }

    private UpdateResult<EventUiModel> loadList(EventUiModel model, Tab tab, int page) {
        return UpdateResult.of(model).effect(LOAD, list(tab, page, model.viewer()));
    }

    private UpdateResult<EventUiModel> loadDetails(EventUiModel model, @Nullable ObjectId id, String notice) {
        if (id == null) {
            return UpdateResult.of(model);
        }
        return UpdateResult.of(model).effect(LOAD, (Dispatcher<EventUiEvent> dialog) ->
                async.onMain(backend.event(id), (stored, error) -> {
                    if (error != null) {
                        Log.err("Failed to load event " + id, error);
                    }
                    if (!dialog.isCurrent()) return;
                    dialog.dispatch(error == null && stored != null
                            ? new EventUiEvent.DetailsLoaded(details(stored), notice) : new EventUiEvent.LoadFailed());
                }));
    }

    /** {@code stored} as the viewer sees it: with their own vote, and the map's picture if the client has it. */
    public Details details(EventMenu.Stored stored) {
        EventData event = stored.event();
        Boolean own = session.data != null && session.data.eventVotes != null && event.id != null
                ? session.data.eventVotes.get(event.id.toString()) : null;
        String region = stored.map() != null ? backend.cachedPreview(stored.map()) : null;
        return new Details(event, stored.map(), stored.author(), own, region,
                stored.map() != null && region == null, Confirm.NONE);
    }

    /** Asks for the picture of the event's map; it arrives as an event of its own. */
    private Effect<EventUiEvent> preview(Details details) {
        return dialog -> {
            if (session.player == null || details.map() == null) {
                return;
            }
            String id = details.id();
            backend.requestPreview(session.player, details.map(), (region, error) -> async.main(() ->
                    dialog.dispatch(region != null ? new EventUiEvent.PreviewReady(id, region)
                            : new EventUiEvent.PreviewFailed(id))));
        };
    }

    // Events

    /** The upcoming events, as the dialog opens before its list has loaded. */
    public EventUiModel openingModel() {
        return EventUiModel.opening(viewer(session), Tab.UPCOMING);
    }

    @Override
    public UpdateResult<EventUiModel> update(EventUiModel model, EventUiEvent event, ControllerContext ctx) {
        if (session.player == null || session.player.con == null || !session.player.con.isConnected()) {
            return UpdateResult.of(model);
        }
        return switch (event) {
            // ---------------------------------------------------------- list
            case EventUiEvent.SelectTab(Tab tab) -> {
                if (model.view() != View.LIST || tab == null || tab == model.catalog().tab()) {
                    yield UpdateResult.of(model);
                }
                yield loadList(model, tab, 1);
            }
            case EventUiEvent.NextPage() -> {
                Catalog catalog = model.catalog();
                if (model.view() != View.LIST || catalog.page() >= catalog.totalPages()) {
                    yield UpdateResult.of(model);
                }
                yield loadList(model, catalog.tab(), catalog.page() + 1);
            }
            case EventUiEvent.PrevPage() -> {
                Catalog catalog = model.catalog();
                if (model.view() != View.LIST || catalog.page() <= 1) {
                    yield UpdateResult.of(model);
                }
                yield loadList(model, catalog.tab(), catalog.page() - 1);
            }
            case EventUiEvent.Refresh() -> model.view() == View.LIST
                    ? loadList(model, model.catalog().tab(), model.catalog().page())
                    : UpdateResult.of(model);
            case EventUiEvent.OpenEvent(int index) -> {
                List<EventData> events = model.catalog().events();
                if (model.view() != View.LIST || index < 0 || index >= events.size()) {
                    yield UpdateResult.of(model);
                }
                yield loadDetails(model, events.get(index).id, "");
            }
            case EventUiEvent.OpenActive() -> {
                EventData active = model.catalog().active();
                if (model.view() != View.LIST || active == null) {
                    yield UpdateResult.of(model);
                }
                yield loadDetails(model, active.id, "");
            }
            case EventUiEvent.OpenVoted() -> {
                if (model.view() != View.LIST) {
                    yield UpdateResult.of(model);
                }
                EventData voted = backend.votedEvent();
                if (voted == null || voted.id == null) {
                    // The vote ended while the list was open.
                    yield UpdateResult.patch(model.withVote(backend.votes()), Screen.slots(SLOT_NOW));
                }
                yield loadDetails(model, voted.id, "");
            }
            case EventUiEvent.Create() -> {
                if (model.view() != View.LIST) {
                    yield UpdateResult.of(model);
                }
                boolean resumed = editor.keptDraft() != null;
                EventUiModel next = model.withEditing(Editing.of(editor.newDraft(null), backend.maps())).withView(View.EDITOR);
                yield UpdateResult.rerender(resumed ? done(next, "event-ui-draft-restored") : next).effect(LOAD, ABANDON);
            }
            case EventUiEvent.ListLoaded(Catalog catalog) -> {
                EventUiModel next = model.withCatalog(catalog).withVote(backend.votes()).withoutFeedback();
                if (model.view() != View.LIST) {
                    yield UpdateResult.of(model.withCatalog(catalog));
                }
                // A turned page changes the list only; another tab changes the line under the tabs as well.
                boolean pageOnly = catalog.tab() == model.catalog().tab() && model.feedback().isEmpty();
                yield pageOnly
                        ? UpdateResult.patch(next, Screen.slots(SLOT_NOW, SLOT_LIST, SLOT_PAGER))
                        : UpdateResult.rerender(next);
            }
            case EventUiEvent.LoadFailed() -> UpdateResult.rerender(refused(model, "event-ui-load-failed"));

            // ---------------------------------------------------------- event
            case EventUiEvent.DetailsLoaded(Details details, String notice) -> {
                EventUiModel next = model.withDetails(details).withEditing(null).withVote(backend.votes())
                        .withView(View.DETAILS);
                UpdateResult<EventUiModel> shown = UpdateResult.rerender(notice == null || notice.isEmpty() ? next : done(next, notice));
                yield details.previewLoading() ? shown.effect(PREVIEW, preview(details)) : shown;
            }
            case EventUiEvent.PreviewReady(String eventId, String region) -> preview(model, eventId, region);
            case EventUiEvent.PreviewFailed(String eventId) -> preview(model, eventId, null);
            case EventUiEvent.BackToList() -> {
                if (model.view() != View.DETAILS) {
                    yield UpdateResult.of(model);
                }
                EventUiModel next = model.withDetails(null).withView(View.LIST);
                // The list is shown as it was and brought up to date: the event may have changed it.
                yield UpdateResult.rerender(next).effect(LOAD, list(next.catalog().tab(), next.catalog().page(), next.viewer()));
            }
            case EventUiEvent.Rate(boolean like) -> {
                Details details = model.details();
                if (model.view() != View.DETAILS || details == null || session.player == null) {
                    yield UpdateResult.of(model);
                }
                if (!backend.rate(session.player, like, details.event())) {
                    yield UpdateResult.of(model);
                }
                yield UpdateResult.patch(model.withDetails(details.withOwnVote(like)), Screen.slots(SLOT_RATING));
            }
            case EventUiEvent.StartVote() -> {
                Details details = model.details();
                if (model.view() != View.DETAILS || details == null || session.player == null || details.event().isActive) {
                    yield UpdateResult.of(model);
                }
                VoteState votes = backend.votes();
                if (votes.running()) {
                    yield UpdateResult.rerender(refused(model.withVote(votes), "event-ui-vote-busy"));
                }
                backend.startVote(session.player, details.event(), false);
                // The vote goes on in the chat, which the dialog covers.
                yield UpdateResult.close(model);
            }
            case EventUiEvent.ForceVote() -> {
                Details details = model.details();
                if (model.view() != View.DETAILS || details == null || session.player == null || details.event().isActive
                        || !session.allowed(PermissionNodes.EVENTS_FORCE_VOTE)) {
                    yield UpdateResult.of(model);
                }
                VoteState votes = backend.votes();
                if (votes.running()) {
                    yield UpdateResult.rerender(refused(
                            model.withVote(votes).withDetails(details.withConfirm(Confirm.NONE)), "event-ui-vote-busy"));
                }
                if (details.confirm() != Confirm.FORCE) {
                    yield UpdateResult.patch(model.withDetails(details.withConfirm(Confirm.FORCE)),
                            Screen.slots(SLOT_LAUNCH));
                }
                backend.startVote(session.player, details.event(), true);
                yield UpdateResult.close(model);
            }
            case EventUiEvent.StopEvent() -> {
                Details details = model.details();
                if (model.view() != View.DETAILS || details == null || !details.event().isActive
                        || !session.allowed(PermissionNodes.EVENTS_STOP)) {
                    yield UpdateResult.of(model);
                }
                if (details.confirm() != Confirm.STOP) {
                    yield UpdateResult.patch(model.withDetails(details.withConfirm(Confirm.STOP)),
                            Screen.slots(SLOT_LAUNCH));
                }
                yield returnToList(model, backend::finishActiveEvent, "event-ui-stopped");
            }
            case EventUiEvent.Returned(Catalog catalog, String notice) -> UpdateResult.rerender(done(
                    model.withDetails(null).withEditing(null).withCatalog(catalog).withVote(backend.votes())
                            .withView(View.LIST),
                    notice));
            case EventUiEvent.StopVote() -> {
                if (model.view() != View.DETAILS || model.details() == null
                        || !session.allowed(PermissionNodes.VOTES_CANCEL)) {
                    yield UpdateResult.of(model);
                }
                backend.stopVote();
                yield UpdateResult.rerender(done(model.withVote(backend.votes()), "event-ui-vote-stopped"));
            }
            case EventUiEvent.CancelConfirm() -> {
                Details details = model.details();
                if (model.view() != View.DETAILS || details == null || details.confirm() == Confirm.NONE) {
                    yield UpdateResult.of(model);
                }
                yield UpdateResult.patch(model.withDetails(details.withConfirm(Confirm.NONE)),
                        Screen.slots(SLOT_LAUNCH));
            }
            case EventUiEvent.OpenMap() -> {
                Details details = model.details();
                if (model.view() != View.DETAILS || details == null || details.map() == null) {
                    yield UpdateResult.of(model);
                }
                MapData map = details.map();
                // The map's dialog takes this one's place, so it opens once this press is dealt with.
                yield UpdateResult.of(model).effect(dialog -> backend.openMap(session, map));
            }
            case EventUiEvent.Edit() -> {
                Details details = model.details();
                if (model.view() != View.DETAILS || details == null) {
                    yield UpdateResult.of(model);
                }
                if (!EventEditorService.canEdit(details.event(), viewer(session).editor())) {
                    yield UpdateResult.rerender(refused(model, Problem.NOT_ALLOWED.key()));
                }
                yield UpdateResult.rerender(model
                        .withEditing(Editing.of(Draft.of(details.event(), details.map()), backend.maps()))
                        .withView(View.EDITOR)).effect(LOAD, ABANDON);
            }

            // ---------------------------------------------------------- editor
            case EventUiEvent.EditorInput input -> editor.update(model, input);
            case EventUiEvent.CancelEdit() -> {
                Editing editing = model.editing();
                if (model.view() != View.EDITOR || editing == null) {
                    yield UpdateResult.of(model);
                }
                if (editing.draft().isNew()) {
                    editor.forget();
                }
                yield leaveEditor(model);
            }
            case EventUiEvent.Saved(SaveResult result) -> {
                Editing editing = model.editing();
                if (!result.saved() || result.event() == null) {
                    Problem problem = result.problem() != null ? result.problem() : Problem.FAILED;
                    yield UpdateResult.rerender(refused(model, problem.key()));
                }
                if (editing != null && editing.draft().isNew()) {
                    editor.forget();
                }
                // The editor stays on screen until the stored event is read; it has nothing left to save.
                EventUiModel left = model.withEditing(null).withView(View.LIST);
                if (result.event().id == null) {
                    // Nothing to read it back by: the list it is now in shows it.
                    yield returnToList(left, () -> CompletableFuture.completedFuture(null), "event-ui-saved");
                }
                yield loadDetails(left, result.event().id, "event-ui-saved");
            }

            // ---------------------------------------------------------- window
            case EventUiEvent.Back() -> {
                if (!session.canGoBack()) {
                    yield UpdateResult.of(model);
                }
                yield UpdateResult.close(model).effect(dialog -> session.menuService.goBack(session));
            }
            case EventUiEvent.Close() -> UpdateResult.close(model);
        };
    }

    private EventUiModel refused(EventUiModel model, String key) {
        return model.withFeedback("[scarlet]" + Iconc.warning + "[] " + Strings.stripColors(t(locale(session), key)), false);
    }

    private EventUiModel done(EventUiModel model, String key) {
        return model.withFeedback("[lime]" + Iconc.ok + "[] " + Strings.stripColors(t(locale(session), key)), true);
    }

    private UpdateResult<EventUiModel> preview(EventUiModel model, String eventId, @Nullable String region) {
        Details details = model.details();
        if (details == null || !details.id().equals(eventId)) {
            return UpdateResult.of(model);
        }
        EventUiModel next = model.withDetails(details.withPreview(region, false));
        return model.view() == View.DETAILS
                ? UpdateResult.patch(next, Screen.slots(SLOT_PREVIEW))
                : UpdateResult.of(next);
    }

    /** Start on the game thread and reload the catalog only after the change reaches storage. */
    private UpdateResult<EventUiModel> returnToList(EventUiModel model, Supplier<CompletionStage<Void>> work, String notice) {
        Tab tab = model.catalog().tab();
        Viewer viewer = model.viewer();
        return UpdateResult.of(model).effect(LOAD, (Dispatcher<EventUiEvent> dialog) -> async.onMain(
                work.get().thenCompose(ignored -> async.supply(() -> backend.catalog(tab, 1, viewer)).future()),
                (catalog, error) -> {
                    if (error != null) {
                        Log.err("Failed to return to the events of tab " + tab, error);
                    }
                    dialog.dispatch(error == null && catalog != null
                            ? new EventUiEvent.Returned(catalog, notice) : new EventUiEvent.LoadFailed());
                }));
    }

    /** Out of the editor: to the event that was being changed, or to the list. */
    private UpdateResult<EventUiModel> leaveEditor(EventUiModel model) {
        if (model.details() != null) {
            return UpdateResult.rerender(model.withEditing(null).withView(View.DETAILS)).effect(LOAD, ABANDON);
        }
        EventUiModel next = model.withEditing(null).withView(View.LIST);
        return UpdateResult.rerender(next).effect(LOAD, list(next.catalog().tab(), next.catalog().page(), next.viewer()));
    }

    // Presses

    @Override
    public EventUiEvent parseEvent(MenuResult result) {
        return EventUiEvent.parse(result);
    }

    // View

    @Override
    public VNode render(EventUiModel model) {
        // The time screen is a few buttons: two columns would only pull them apart.
        return model.view() == View.TIME && model.editing() != null
                ? Screen.compact(screen -> window(model, screen))
                : Screen.each(screen -> window(model, screen));
    }

    /** The menu laid out for one class of screens. */
    VNode window(EventUiModel model, Screen screen) {
        Editing editing = model.editing();
        return switch (model.view()) {
            case DETAILS -> model.details() != null
                    ? browseView.detailsWindow(model, model.details(), screen, session)
                    : browseView.listWindow(model, screen, session);
            case EDITOR -> editing != null
                    ? editorView.editorWindow(model, editing, screen, session)
                    : browseView.listWindow(model, screen, session);
            case MAPS -> editing != null
                    ? editorView.mapsWindow(editing, screen, session) : browseView.listWindow(model, screen, session);
            case TIME -> editing != null
                    ? editorView.timeWindow(editing, screen, session) : browseView.listWindow(model, screen, session);
            case LIST -> browseView.listWindow(model, screen, session);
        };
    }
}
