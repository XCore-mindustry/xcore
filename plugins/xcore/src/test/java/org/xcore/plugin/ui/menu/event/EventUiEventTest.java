package org.xcore.plugin.ui.menu.event;

import mindustry.ui.builder.MenuResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.ui.menu.event.EventUiEvent.EditorAction;
import org.xcore.plugin.ui.menu.event.EventUiEvent.Fields;
import org.xcore.plugin.ui.menu.event.EventUiModel.Tab;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class EventUiEventTest {

    private static MenuResult result(String action) {
        return new MenuResult(action);
    }

    @Test
    @DisplayName("every button of the menu is read back as the event it stands for")
    void parse() {
        Map<String, EventUiEvent> presses = new HashMap<>();
        presses.put("action:tab:major", new EventUiEvent.SelectTab(Tab.MAJOR));
        presses.put("action:page:next", new EventUiEvent.NextPage());
        presses.put("action:page:prev", new EventUiEvent.PrevPage());
        presses.put("action:refresh", new EventUiEvent.Refresh());
        presses.put("action:event:7", new EventUiEvent.OpenEvent(7));
        presses.put("action:active", new EventUiEvent.OpenActive());
        presses.put("action:voted", new EventUiEvent.OpenVoted());
        presses.put("action:create", new EventUiEvent.Create());
        presses.put("action:list", new EventUiEvent.BackToList());
        presses.put("action:like", new EventUiEvent.Rate(true));
        presses.put("action:dislike", new EventUiEvent.Rate(false));
        presses.put("action:vote", new EventUiEvent.StartVote());
        presses.put("action:force", new EventUiEvent.ForceVote());
        presses.put("action:stop", new EventUiEvent.StopEvent());
        presses.put("action:stop_vote", new EventUiEvent.StopVote());
        presses.put("action:confirm:cancel", new EventUiEvent.CancelConfirm());
        presses.put("action:map", new EventUiEvent.OpenMap());
        presses.put("action:edit", new EventUiEvent.Edit());
        presses.put("action:edit:cancel", new EventUiEvent.CancelEdit());
        presses.put("action:edit:map", new EventUiEvent.EditorPress(null, EditorAction.PICK_MAP));
        presses.put("action:edit:start", new EventUiEvent.EditorPress(null, EditorAction.PICK_START));
        presses.put("action:edit:end", new EventUiEvent.EditorPress(null, EditorAction.PICK_END));
        presses.put("action:edit:temporary", new EventUiEvent.EditorPress(null, EditorAction.TOGGLE_TEMPORARY));
        presses.put("action:edit:major", new EventUiEvent.EditorPress(null, EditorAction.TOGGLE_MAJOR));
        presses.put("action:edit:save", new EventUiEvent.EditorPress(null, EditorAction.SAVE));
        presses.put("action:maps:search", new EventUiEvent.SearchMaps(""));
        presses.put("action:maps:prev", new EventUiEvent.MapsPage(-1));
        presses.put("action:maps:next", new EventUiEvent.MapsPage(1));
        presses.put("action:maps:pick:12", new EventUiEvent.ChooseMap(12));
        presses.put("action:editor", new EventUiEvent.BackToEditor());
        presses.put("action:time:hour_back", new EventUiEvent.TimeStep(EventTime.Step.HOUR_BACK));
        presses.put("action:time:set:in_hour", new EventUiEvent.TimeShortcut(EventTime.Shortcut.IN_HOUR));
        presses.put("action:time:clear", new EventUiEvent.ClearTime());
        presses.put("action:time:apply", new EventUiEvent.ApplyTime());
        presses.put("action:back", new EventUiEvent.Back());
        presses.forEach((action, event) ->
                assertThat(EventUiEvent.parse(result(action))).as(action).isEqualTo(event));

        // A dialog closed without a press, and a press that is not of this menu.
        assertThat(EventUiEvent.parse(new MenuResult())).isEqualTo(new EventUiEvent.Close());
        assertThat(EventUiEvent.parse(null)).isEqualTo(new EventUiEvent.Close());
        for (String unknown : List.of("action:nonsense", "action:tab:nonsense", "action:event:x",
                "action:maps:pick:", "action:edit:nonsense", "action:time:nonsense", "action:time:set:nonsense")) {
            assertThat(EventUiEvent.parse(result(unknown))).as(unknown).isNull();
        }
    }

    @Test
    @DisplayName("a press of the editor and of the search comes with what the fields hold")
    void parse_readsFields() {

        MenuResult save = result("action:edit:save");
        save.values.put(EventUiEvent.FIELD_NAME, "Турнир");
        save.values.put(EventUiEvent.FIELD_DESCRIPTION, "Командный");
        assertThat(EventUiEvent.parse(save)).isEqualTo(
                new EventUiEvent.EditorPress(new Fields("Турнир", "Командный"), EditorAction.SAVE));

        MenuResult search = result("action:maps:search");
        search.values.put(EventUiEvent.FIELD_MAP_QUERY, "caldera");
        assertThat(EventUiEvent.parse(search)).isEqualTo(new EventUiEvent.SearchMaps("caldera"));
    }
}
