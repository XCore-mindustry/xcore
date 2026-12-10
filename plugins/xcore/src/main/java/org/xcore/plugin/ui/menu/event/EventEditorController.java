package org.xcore.plugin.ui.menu.event;

import arc.util.Log;
import arc.util.Strings;
import lombok.RequiredArgsConstructor;
import mindustry.gen.Iconc;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.permission.PermissionNodes;
import org.xcore.plugin.service.EventEditorService;
import org.xcore.plugin.service.EventEditorService.Draft;
import org.xcore.plugin.service.EventEditorService.Editor;
import org.xcore.plugin.service.EventEditorService.MapChoice;
import org.xcore.plugin.service.EventEditorService.Problem;
import org.xcore.plugin.service.EventEditorService.SaveResult;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.ui.kit.Screen;
import org.xcore.plugin.ui.menu.EventMenu;
import org.xcore.plugin.ui.menu.event.EventUiEvent.EditorAction;
import org.xcore.plugin.ui.menu.event.EventUiEvent.EditorInput;
import org.xcore.plugin.ui.menu.event.EventUiEvent.Fields;
import org.xcore.plugin.ui.menu.event.EventUiModel.Editing;
import org.xcore.plugin.ui.menu.event.EventUiModel.Tab;
import org.xcore.plugin.ui.menu.event.EventUiModel.TimeField;
import org.xcore.plugin.ui.menu.event.EventUiModel.View;
import org.xcore.plugin.ui.menu.event.EventUiModel.Viewer;
import org.xcore.ui.runtime.Dispatcher;
import org.xcore.ui.runtime.UpdateResult;

import java.time.Clock;
import java.util.List;

import static org.xcore.plugin.ui.kit.Texts.locale;
import static org.xcore.plugin.ui.kit.Texts.t;
import static org.xcore.plugin.ui.menu.event.EventUiController.LOAD;
import static org.xcore.plugin.ui.menu.event.EventUiController.SLOT_FLAGS;
import static org.xcore.plugin.ui.menu.event.EventUiController.SLOT_MAPS;
import static org.xcore.plugin.ui.menu.event.EventUiController.SLOT_MAPS_PAGER;
import static org.xcore.plugin.ui.menu.event.EventUiController.SLOT_TIME;
import static org.xcore.plugin.ui.menu.event.EventUiController.viewer;

/** The draft, map and time picker transitions, and the one save in flight for this dialog. */
@RequiredArgsConstructor
final class EventEditorController {
    private final EventMenu backend;
    private final Async async;
    private final Session session;
    private final Clock clock;
    private final EventEditorView editorView;
    private boolean saving;

    /**
     * The menu on the editor of a new event.
     *
     * @param map the map the event is for; {@code null} leaves it to be picked
     */
    EventUiModel creating(Viewer viewer, @Nullable MapChoice map) {
        Draft draft = newDraft(map);
        remember(draft);
        return EventUiModel.opening(viewer, Tab.UPCOMING)
                .withVote(backend.votes())
                .withEditing(Editing.of(draft, backend.maps()))
                .withView(View.EDITOR);
    }

    /** A new event: the one the player was writing when the dialog was closed, if there is one. */
    Draft newDraft(@Nullable MapChoice map) {
        Draft kept = keptDraft();
        Draft draft = kept != null ? kept : Draft.blank(null);
        return map != null ? draft.withMap(map) : draft;
    }

    @Nullable Draft keptDraft() {
        if (!session.hasDraft(Draft.class)) {
            return null;
        }
        Draft kept = session.getDraft(Draft.class);
        return kept != null && kept.isNew() ? kept : null;
    }

    /** Keeps a new event with the player, so that closing the dialog by accident loses nothing. */
    private void remember(Draft draft) {
        if (draft.isNew()) {
            session.setDraft(Draft.class, draft);
        }
    }

    void forget() {
        session.clearDraft(Draft.class);
    }

    UpdateResult<EventUiModel> update(EventUiModel model, EditorInput event) {
        return switch (event) {
            case EventUiEvent.EditorPress(Fields fields, EditorAction action) -> {
                Editing editing = model.editing();
                if (model.view() != View.EDITOR || editing == null || action == null) {
                    yield UpdateResult.of(model);
                }
                yield press(model, editing.withDraft(typed(editing.draft(), fields)), action);
            }
            // ---------------------------------------------------------- maps
            case EventUiEvent.SearchMaps(String query) -> {
                Editing editing = model.editing();
                if (model.view() != View.MAPS || editing == null) {
                    yield UpdateResult.of(model);
                }
                yield UpdateResult.patch(model.withEditing(editing.withMaps(query, 1)),
                        Screen.slots(SLOT_MAPS, SLOT_MAPS_PAGER));
            }
            case EventUiEvent.MapsPage(int delta) -> {
                Editing editing = model.editing();
                if (model.view() != View.MAPS || editing == null) {
                    yield UpdateResult.of(model);
                }
                int page = Math.clamp(editorView.mapsPage(editing) + (long) delta, 1, editorView.mapsPages(editing));
                yield UpdateResult.patch(model.withEditing(editing.withMaps(editing.mapsQuery(), page)),
                        Screen.slots(SLOT_MAPS, SLOT_MAPS_PAGER));
            }
            case EventUiEvent.ChooseMap(int index) -> {
                Editing editing = model.editing();
                List<MapChoice> found = editing == null ? List.of() : editing.found();
                if (model.view() != View.MAPS || index < 0 || index >= found.size()) {
                    yield UpdateResult.of(model);
                }
                Draft draft = editing.draft().withMap(found.get(index));
                remember(draft);
                yield UpdateResult.rerender(model.withEditing(editing.withDraft(draft)).withView(View.EDITOR));
            }
            case EventUiEvent.BackToEditor() -> {
                if (model.editing() == null || (model.view() != View.MAPS && model.view() != View.TIME)) {
                    yield UpdateResult.of(model);
                }
                yield UpdateResult.rerender(model.withView(View.EDITOR));
            }

            // ---------------------------------------------------------- time
            case EventUiEvent.TimeStep(EventTime.Step step) -> {
                Editing editing = model.editing();
                if (model.view() != View.TIME || editing == null || step == null) {
                    yield UpdateResult.of(model);
                }
                yield picked(model, editing, EventTime.step(editing.picked(), step, clock));
            }
            case EventUiEvent.TimeShortcut(EventTime.Shortcut shortcut) -> {
                Editing editing = model.editing();
                if (model.view() != View.TIME || editing == null || shortcut == null) {
                    yield UpdateResult.of(model);
                }
                // The end of an event is counted from its start.
                long anchor = editing.field() == TimeField.END ? editing.draft().plannedStart() : 0L;
                yield picked(model, editing, EventTime.shortcut(shortcut, anchor, clock));
            }
            case EventUiEvent.ClearTime() -> {
                Editing editing = model.editing();
                if (model.view() != View.TIME || editing == null) {
                    yield UpdateResult.of(model);
                }
                yield picked(model, editing, 0L);
            }
            case EventUiEvent.ApplyTime() -> {
                Editing editing = model.editing();
                if (model.view() != View.TIME || editing == null) {
                    yield UpdateResult.of(model);
                }
                Draft draft = editing.field() == TimeField.START
                        ? editing.draft().withPlannedStart(editing.picked())
                        : editing.draft().withPlannedEnd(editing.picked());
                remember(draft);
                EventUiModel next = model.withEditing(editing.withDraft(draft)).withView(View.EDITOR);
                // Said at once: the two times are set on a screen that shows only one of them.
                yield UpdateResult.rerender(EventEditorService.endsBeforeStart(draft)
                        ? refused(next, Problem.END_BEFORE_START.key()) : next);
            }
        };
    }

    private EventUiModel refused(EventUiModel model, String key) {
        return model.withFeedback("[scarlet]" + Iconc.warning + "[] " + Strings.stripColors(t(locale(session), key)), false);
    }

    /** {@code draft} with what the text fields held; a press that came without them changes nothing. */
    private static Draft typed(Draft draft, @Nullable Fields fields) {
        if (fields == null) {
            return draft;
        }
        return draft.withTexts(fields.name() != null ? fields.name() : draft.name(),
                fields.description() != null ? fields.description() : draft.description());
    }

    private UpdateResult<EventUiModel> press(EventUiModel model, Editing editing, EditorAction action) {
        Draft draft = editing.draft();
        remember(draft);
        return switch (action) {
            case PICK_MAP -> UpdateResult.rerender(model.withEditing(editing.withMaps("", 1)).withView(View.MAPS));
            case PICK_START -> UpdateResult.rerender(model
                    .withEditing(editing.withPicked(TimeField.START, draft.plannedStart())).withView(View.TIME));
            case PICK_END -> UpdateResult.rerender(model
                    .withEditing(editing.withPicked(TimeField.END, draft.plannedEnd())).withView(View.TIME));
            case TOGGLE_TEMPORARY -> flags(model, editing.withDraft(draft.withTemporary(!draft.temporary())));
            case TOGGLE_MAJOR -> session.allowed(PermissionNodes.EVENTS_CREATE_MAJOR)
                    ? flags(model, editing.withDraft(draft.withMajor(!draft.major())))
                    : UpdateResult.of(model.withEditing(editing));
            case SAVE -> save(model.withEditing(editing));
        };
    }

    private UpdateResult<EventUiModel> flags(EventUiModel model, Editing editing) {
        remember(editing.draft());
        EventUiModel next = model.withEditing(editing);
        // What the last press was refused for may no longer hold, so the band above goes too.
        return model.feedback().isEmpty()
                ? UpdateResult.patch(next, Screen.slots(SLOT_FLAGS))
                : UpdateResult.rerender(next.withoutFeedback());
    }

    private UpdateResult<EventUiModel> save(EventUiModel model) {
        if (saving) {
            return UpdateResult.of(model);
        }
        Draft draft = model.editing().draft();
        Problem problem = EventEditorService.validate(draft);
        if (problem != null) {
            return UpdateResult.rerender(refused(model, problem.key()));
        }
        saving = true;
        Editor editor = viewer(session).editor();
        String fallback = EventEditorView.defaultName(session);
        return UpdateResult.of(model).effect(LOAD, (Dispatcher<EventUiEvent> dialog) ->
                async.supply(() -> backend.save(draft, editor, fallback)).thenMain((result, error) -> {
                    saving = false;
                    if (error != null) {
                        Log.err("Failed to save an event", error);
                    }
                    // Clear the saved draft even after closing, but keep a newer draft the player started.
                    if (error == null && result != null && result.saved() && draft.isNew() && keptDraft() == draft) {
                        forget();
                    }
                    dialog.dispatch(new EventUiEvent.Saved(error == null && result != null
                            ? result : new SaveResult(null, Problem.FAILED)));
                }));
    }

    private UpdateResult<EventUiModel> picked(EventUiModel model, Editing editing, long time) {
        return UpdateResult.patch(model.withEditing(editing.withPicked(editing.field(), time)),
                Screen.slots(SLOT_TIME));
    }
}
