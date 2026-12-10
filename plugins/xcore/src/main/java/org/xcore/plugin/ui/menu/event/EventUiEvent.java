package org.xcore.plugin.ui.menu.event;

import mindustry.ui.builder.MenuResult;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.service.EventEditorService.SaveResult;
import org.xcore.plugin.ui.menu.event.EventUiModel.Catalog;
import org.xcore.plugin.ui.menu.event.EventUiModel.Details;
import org.xcore.plugin.ui.menu.event.EventUiModel.Tab;

import java.util.Objects;

/**
 * What the player pressed in the events menu, and what storage answered.
 *
 * <p>A press names a position in the model, never an id: what a button sends is written into
 * the dialog the client receives.
 */
public sealed interface EventUiEvent {

    /** The text fields of the editor and of the search for a map, by the names the client sends them under. */
    String FIELD_NAME = "field_event_name";
    String FIELD_DESCRIPTION = "field_event_description";
    String FIELD_MAP_QUERY = "field_event_map";

    // --- The list ---
    record SelectTab(Tab tab) implements EventUiEvent {}
    record NextPage() implements EventUiEvent {}
    record PrevPage() implements EventUiEvent {}
    record Refresh() implements EventUiEvent {}
    /** A row of the list: a position on the page. */
    record OpenEvent(int index) implements EventUiEvent {}
    /** The event that is running. */
    record OpenActive() implements EventUiEvent {}
    /** The event being voted for. */
    record OpenVoted() implements EventUiEvent {}
    record Create() implements EventUiEvent {}

    // --- An event ---
    record BackToList() implements EventUiEvent {}
    record Rate(boolean like) implements EventUiEvent {}
    record StartVote() implements EventUiEvent {}
    /** Starts the event without a vote; asked twice. */
    record ForceVote() implements EventUiEvent {}
    /** Ends the running event; asked twice. */
    record StopEvent() implements EventUiEvent {}
    record StopVote() implements EventUiEvent {}
    /** The answer "no" to what {@link ForceVote} or {@link StopEvent} asked. */
    record CancelConfirm() implements EventUiEvent {}
    record OpenMap() implements EventUiEvent {}
    record Edit() implements EventUiEvent {}

    // --- The editor ---
    sealed interface EditorInput extends EventUiEvent {}

    /** What the text fields held when a button of the editor was pressed. */
    record Fields(String name, String description) {
    }

    enum EditorAction {
        PICK_MAP, PICK_START, PICK_END, TOGGLE_TEMPORARY, TOGGLE_MAJOR, SAVE
    }

    /** @param fields {@code null} when the press came without the fields */
    record EditorPress(@Nullable Fields fields, EditorAction action) implements EditorInput {}
    record CancelEdit() implements EventUiEvent {}

    // --- The maps of the editor ---
    record SearchMaps(String query) implements EditorInput {}
    record MapsPage(int delta) implements EditorInput {}
    /** A map of the list: a position among those found. */
    record ChooseMap(int index) implements EditorInput {}
    record BackToEditor() implements EditorInput {}

    // --- A time of the editor ---
    record TimeStep(EventTime.Step step) implements EditorInput {}
    record TimeShortcut(EventTime.Shortcut shortcut) implements EditorInput {}
    record ClearTime() implements EditorInput {}
    record ApplyTime() implements EditorInput {}

    // --- What storage answered ---
    record ListLoaded(Catalog catalog) implements EventUiEvent {}
    /** @param notice what to tell the player along with the event; empty for nothing */
    record DetailsLoaded(Details details, String notice) implements EventUiEvent {}
    record LoadFailed() implements EventUiEvent {}
    /** What was on screen is done with; {@code catalog} is the list after that, {@code notice} what to say above it. */
    record Returned(Catalog catalog, String notice) implements EventUiEvent {}
    record Saved(SaveResult result) implements EventUiEvent {}
    record PreviewReady(String eventId, String region) implements EventUiEvent {}
    record PreviewFailed(String eventId) implements EventUiEvent {}

    // --- The window ---
    /** Back to the menu this one was opened from. */
    record Back() implements EventUiEvent {}
    record Close() implements EventUiEvent {}

    // --- Presses ---

    /** The press {@code result} stands for; {@code null} for one that is not of this menu. */
    static @Nullable EventUiEvent parse(@Nullable MenuResult result) {
        if (result == null || result.wasCancelled() || result.result == null) {
            return new Close();
        }
        String res = result.result.trim();
        return switch (res) {
            case "action:page:next" -> new NextPage();
            case "action:page:prev" -> new PrevPage();
            case "action:refresh" -> new Refresh();
            case "action:active" -> new OpenActive();
            case "action:voted" -> new OpenVoted();
            case "action:create" -> new Create();
            case "action:list" -> new BackToList();
            case "action:like" -> new Rate(true);
            case "action:dislike" -> new Rate(false);
            case "action:vote" -> new StartVote();
            case "action:force" -> new ForceVote();
            case "action:stop" -> new StopEvent();
            case "action:stop_vote" -> new StopVote();
            case "action:confirm:cancel" -> new CancelConfirm();
            case "action:map" -> new OpenMap();
            case "action:edit" -> new Edit();
            case "action:edit:cancel" -> new CancelEdit();
            case "action:maps:search" -> new SearchMaps(Objects.requireNonNullElse(
                    value(result, FIELD_MAP_QUERY), ""));
            case "action:maps:prev" -> new MapsPage(-1);
            case "action:maps:next" -> new MapsPage(1);
            case "action:editor" -> new BackToEditor();
            case "action:time:clear" -> new ClearTime();
            case "action:time:apply" -> new ApplyTime();
            case "action:back" -> new Back();
            default -> parseNamed(res, result);
        };
    }

    /** A press that names what it is about; {@code null} for one that is not of this menu. */
    private static @Nullable EventUiEvent parseNamed(String res, MenuResult result) {
        if (res.startsWith("action:tab:")) {
            Tab tab = Tab.of(res.substring("action:tab:".length()));
            return tab == null ? null : new SelectTab(tab);
        }
        if (res.startsWith("action:event:")) {
            Integer index = number(res, "action:event:");
            return index == null ? null : new OpenEvent(index);
        }
        if (res.startsWith("action:maps:pick:")) {
            Integer index = number(res, "action:maps:pick:");
            return index == null ? null : new ChooseMap(index);
        }
        if (res.startsWith("action:edit:")) {
            EditorAction action = switch (res.substring("action:edit:".length())) {
                case "map" -> EditorAction.PICK_MAP;
                case "start" -> EditorAction.PICK_START;
                case "end" -> EditorAction.PICK_END;
                case "temporary" -> EditorAction.TOGGLE_TEMPORARY;
                case "major" -> EditorAction.TOGGLE_MAJOR;
                case "save" -> EditorAction.SAVE;
                default -> null;
            };
            return action == null ? null : new EditorPress(fields(result), action);
        }
        if (res.startsWith("action:time:set:")) {
            EventTime.Shortcut shortcut = EventTime.Shortcut.of(res.substring("action:time:set:".length()));
            return shortcut == null ? null : new TimeShortcut(shortcut);
        }
        if (res.startsWith("action:time:")) {
            EventTime.Step step = EventTime.Step.of(res.substring("action:time:".length()));
            return step == null ? null : new TimeStep(step);
        }
        return null;
    }

    private static @Nullable Integer number(String res, String prefix) {
        try {
            return Integer.parseInt(res.substring(prefix.length()));
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static @Nullable String value(MenuResult result, String field) {
        return result.values != null && result.values.get(field) instanceof String text ? text : null;
    }

    /** The texts of the editor as the client sent them along with the press. */
    private static @Nullable Fields fields(MenuResult result) {
        String name = value(result, FIELD_NAME);
        String description = value(result, FIELD_DESCRIPTION);
        return name == null && description == null ? null : new Fields(name, description);
    }
}
