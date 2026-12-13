package org.xcore.plugin.ui.menu.event;

import arc.util.Strings;
import jakarta.inject.Named;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.gen.Iconc;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.service.EventEditorService;
import org.xcore.plugin.service.EventEditorService.Draft;
import org.xcore.plugin.service.EventEditorService.MapChoice;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.ui.kit.Accent;
import org.xcore.plugin.ui.kit.Kit;
import org.xcore.plugin.ui.kit.Screen;
import org.xcore.plugin.ui.kit.TextWidth;
import org.xcore.plugin.ui.menu.event.EventUiModel.Editing;
import org.xcore.plugin.ui.menu.event.EventUiModel.TimeField;
import org.xcore.ui.Text;
import org.xcore.ui.Ui;
import org.xcore.ui.VNode;

import java.time.Clock;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import static com.ospx.flubundle.Bundle.args;
import static org.xcore.plugin.ui.kit.Kit.GAP;
import static org.xcore.plugin.ui.kit.Texts.locale;
import static org.xcore.plugin.ui.kit.Texts.t;
import static org.xcore.plugin.ui.menu.event.EventUiController.SLOT_FLAGS;
import static org.xcore.plugin.ui.menu.event.EventUiController.SLOT_MAPS;
import static org.xcore.plugin.ui.menu.event.EventUiController.SLOT_MAPS_PAGER;
import static org.xcore.plugin.ui.menu.event.EventUiController.SLOT_TIME;
import static org.xcore.plugin.ui.menu.event.EventUiEvent.FIELD_DESCRIPTION;
import static org.xcore.plugin.ui.menu.event.EventUiEvent.FIELD_MAP_QUERY;
import static org.xcore.plugin.ui.menu.event.EventUiEvent.FIELD_NAME;

/**
 * The screens of the events menu that write an event: the editor, and the screens it opens to
 * pick the event's map and its times.
 */
@Singleton
@RequiredArgsConstructor
public class EventEditorView {

    private static final float GLYPH = 24f;

    /** In the server's own zone: the times of an event are the ones its staff plans by. */
    @Named("serverZone")
    private final Clock clock;
    private final TomlSecretsConfig secrets;

    private ZoneId zone() {
        return clock.getZone();
    }

    private int mapsPerPage() {
        return Math.max(1, secrets.pagination.mapsPerPage);
    }

    // ------------------------------------------------------------------ editor

    VNode editorWindow(EventUiModel model, Editing editing, Screen screen, Session session) {
        Localization local = locale(session);
        float width = screen.width();
        float inner = width - 2f * Kit.MARGIN;
        Draft draft = editing.draft();
        return Kit.window(window -> {
            window.add(Kit.header(width, TextWidth.fit("[accent]" + Iconc.pencil + "[] [white]"
                    + t(local, draft.isNew() ? "event-ui-editor-new" : "event-ui-editor-edit") + "[]", inner)
                    + "\n" + EventTime.serverTime(clock, inner, local))).row();
            window.add(Kit.line(width, Accent.PURPLE)).row();
            if (!model.feedback().isBlank()) {
                window.add(Kit.feedback(width, model.feedback(), model.success())).row();
            }

            Kit.body(window, screen, body -> body.add(Kit.columns(screen,
                    List.of(textsCard(draft, screen.card(), session)),
                    List.of(mapChoiceCard(draft, screen.card(), local), scheduleCard(model, draft, screen, local)))).row());

            window.add(Kit.bar(width, List.of(
                    new Kit.Action("[lime]" + Iconc.save + "[] " + t(local, "event-ui-save"), "action:edit:save"),
                    new Kit.Action("[lightgray]" + Iconc.cancel + "[] " + t(local, "cancel"), "action:edit:cancel")))).row();
        });
    }

    /** The name and the description. The client sends what they hold with every press of the dialog. */
    private VNode textsCard(Draft draft, float width, Session session) {
        Localization local = locale(session);
        return Kit.card(width, Accent.BLUE, Iconc.pencil + " " + t(local, "event-ui-texts"), (content, inner) -> {
            content.labelWrap(Text.raw("[lightgray]" + t(local, "event-ui-name") + "[]"),
                    l -> l.width(inner).padBottom(2f)).row();
            content.field(FIELD_NAME, f -> f
                    .value(draft.name())
                    .hint(defaultName(session))
                    .maxLength(EventEditorService.NAME_LENGTH)
                    .layout(l -> l.width(inner).height(Kit.FIELD_HEIGHT).padBottom(GAP))).row();
            content.labelWrap(Text.raw("[lightgray]" + t(local, "event-ui-description") + "[]"),
                    l -> l.width(inner).padBottom(2f)).row();
            content.field(FIELD_DESCRIPTION, f -> f
                    .value(draft.description())
                    .hint(Strings.stripColors(t(local, "event-ui-description-hint")))
                    .maxLength(EventEditorService.DESCRIPTION_LENGTH)
                    .layout(l -> l.width(inner).height(Kit.FIELD_HEIGHT))).row();
        });
    }

    private VNode mapChoiceCard(Draft draft, float width, Localization local) {
        return Kit.card(width, Accent.GOLD, Iconc.map + " " + t(local, "event-ui-map"), (content, inner) ->
                content.add(choice("action:edit:map", inner, mapName(draft.map(), local),
                        draft.map() == null || blank(draft.map().author()) ? ""
                                : "[lightgray]" + TextWidth.escape(Strings.stripColors(draft.map().author())) + "[]",
                        0f)).row());
    }

    private VNode scheduleCard(EventUiModel model, Draft draft, Screen screen, Localization local) {
        return Kit.card(screen.card(), Accent.ORANGE, Iconc.play + " " + t(local, "event-ui-schedule"), (content, inner) -> {
            content.add(choice("action:edit:start", inner, "[lightgray]" + t(local, "event-ui-start") + "[]",
                    EventTime.shown(draft.plannedStart(), zone(), local), Kit.TAB_GAP)).row();
            content.add(choice("action:edit:end", inner, "[lightgray]" + t(local, "event-ui-end") + "[]",
                    EventTime.shown(draft.plannedEnd(), zone(), local), GAP)).row();
            content.slot(screen.slot(SLOT_FLAGS), slot -> {
                slot.layout(l -> l.width(inner));
                boolean major = model.viewer().createMajor();
                slot.add(toggle("action:edit:temporary", draft.temporary(), t(local, "event-ui-temporary"),
                        t(local, "event-ui-temporary-hint"), inner, major ? Kit.TAB_GAP : 0f)).row();
                if (major) {
                    slot.add(toggle("action:edit:major", draft.major(), t(local, "event-ui-major"),
                            t(local, "event-ui-major-hint"), inner, 0f)).row();
                }
            }).row();
        });
    }

    /** A row that opens the screen where its value is picked: what it is, the value, and an arrow. */
    private static VNode choice(String action, float width, String first, String second, float padBottom) {
        return Ui.buttonTable(action, row -> {
            row.style("flatTogglet").margin(Kit.MARGIN);
            row.layout(l -> l.width(width).padBottom(padBottom));
            float text = width - 2f * Kit.MARGIN - GAP - GLYPH;
            row.add(Ui.labelWrap(Text.raw(TextWidth.fit(first, text)
                            + (second.isEmpty() ? "" : "\n" + TextWidth.fit(second, text))),
                    l -> l.width(text).padRight(GAP)));
            row.label(Text.raw("[accent]" + Iconc.right + "[]"), l -> l.width(GLYPH));
        });
    }

    /** A yes or no of the event, as a row that is pressed as a whole. */
    private static VNode toggle(String action, boolean on, String title, String hint, float width, float padBottom) {
        float text = width - 2f * Kit.MARGIN - GLYPH - GAP;
        return Ui.buttonTable(action, row -> {
            row.style("flatTogglet").checked(on).margin(Kit.MARGIN);
            row.layout(l -> l.width(width).padBottom(padBottom));
            row.label(Text.raw(on ? "[lime]" + Iconc.ok + "[]" : "[gray]" + Iconc.cancel + "[]"),
                    l -> l.width(GLYPH).padRight(GAP));
            row.add(Ui.labelWrap(Text.raw((on ? "[white]" : "[lightgray]") + title + "[]\n[gray]" + hint + "[]"),
                    l -> l.width(text)));
        });
    }

    // ------------------------------------------------------------------ maps

    VNode mapsWindow(Editing editing, Screen screen, Session session) {
        Localization local = locale(session);
        float width = screen.width();
        float inner = width - 2f * Kit.MARGIN;
        return Kit.window(window -> {
            window.add(Kit.header(width, TextWidth.fit("[accent]" + Iconc.map + "[] [white]"
                    + t(local, "event-ui-maps-title") + "[]", inner))).row();
            window.add(Kit.line(width, Accent.GOLD)).row();

            // The field and a button beside it: a phone's keyboard has no key that sends the search.
            float field = width - Kit.GLYPH_BUTTON - Kit.TAB_GAP;
            window.add(Ui.table(search -> {
                search.layout(l -> l.padBottom(GAP));
                search.field(FIELD_MAP_QUERY, f -> f
                        .value(editing.mapsQuery())
                        .hint(Strings.stripColors(t(local, "map-ui-search-hint")))
                        .enter("action:maps:search")
                        .layout(l -> l.width(field).height(Kit.FIELD_HEIGHT).padRight(Kit.TAB_GAP)));
                search.button(Text.raw("[accent]" + Iconc.zoom + "[]"), "action:maps:search", b -> b
                        .style("flatBordert")
                        .layout(l -> l.width(Kit.GLYPH_BUTTON).height(Kit.FIELD_HEIGHT)));
            })).row();

            int pages = mapsPages(editing);
            int page = mapsPage(editing);
            window.slot(screen.slot(SLOT_MAPS), slot ->
                    slot.add(Kit.pane(screen, list -> mapRows(list, editing, page, screen, local)))).row();
            window.slot(screen.slot(SLOT_MAPS_PAGER), slot -> slot.add(Kit.pager(width, page + " / " + pages,
                    page > 1 ? "action:maps:prev" : null,
                    page < pages ? "action:maps:next" : null, null))).row();

            window.add(Kit.bar(width, List.of(new Kit.Action(
                    "[lightgray]" + Iconc.left + "[] " + t(local, "event-ui-to-editor"), "action:editor")))).row();
        });
    }

    private void mapRows(Ui.TableBuilder list, Editing editing, int page, Screen screen, Localization local) {
        List<MapChoice> found = editing.found();
        if (found.isEmpty()) {
            list.add(Kit.note(screen.cards(), Strings.stripColors(t(local, "map-ui-no-maps-found")))).row();
            return;
        }
        int perPage = mapsPerPage();
        int from = (page - 1) * perPage;
        int to = Math.min(found.size(), from + perPage);
        MapChoice current = editing.draft().map();
        for (int i = from; i < to; i++) {
            MapChoice map = found.get(i);
            String author = blank(map.author()) ? ""
                    : "[lightgray]" + TextWidth.escape(Strings.stripColors(map.author())) + "[]";
            list.add(Kit.row("action:maps:pick:" + i, screen.cards(), same(map, current), true, (row, inner) ->
                    row.add(Ui.labelWrap(Text.raw(TextWidth.fit(mapName(map, local), inner)
                                    + (author.isEmpty() ? "" : "\n" + TextWidth.fit(author, inner))),
                            l -> l.width(inner))))).row();
        }
    }

    /** Whether the two are the same map of the server: by the file, or by the name where a file is not known. */
    private static boolean same(MapChoice map, @Nullable MapChoice other) {
        if (other == null) {
            return false;
        }
        if (!blank(map.fileName()) && !blank(other.fileName())) {
            return map.fileName().equalsIgnoreCase(other.fileName());
        }
        return Objects.equals(map.name(), other.name());
    }

    int mapsPages(Editing editing) {
        int perPage = mapsPerPage();
        return Math.max(1, (editing.found().size() + perPage - 1) / perPage);
    }

    int mapsPage(Editing editing) {
        return Math.clamp(editing.mapsPage(), 1, mapsPages(editing));
    }

    // ------------------------------------------------------------------ time

    VNode timeWindow(Editing editing, Screen screen, Session session) {
        Localization local = locale(session);
        float width = screen.width();
        float inner = width - 2f * Kit.MARGIN;
        boolean start = editing.field() == TimeField.START;
        return Kit.window(window -> {
            window.add(Kit.header(width, TextWidth.fit("[accent]" + Iconc.play + "[] [white]"
                    + t(local, start ? "event-ui-time-start" : "event-ui-time-end") + "[]", inner)
                    + "\n" + EventTime.serverTime(clock, inner, local))).row();
            window.add(Kit.line(width, Accent.ORANGE)).row();

            window.slot(screen.slot(SLOT_TIME), slot ->
                    slot.add(Kit.pane(screen, body -> time(body, editing, width, local)))).row();

            window.add(Kit.bar(width, List.of(
                    new Kit.Action("[lime]" + Iconc.ok + "[] " + t(local, "event-ui-time-apply"), "action:time:apply"),
                    new Kit.Action("[lightgray]" + Iconc.left + "[] " + t(local, "back"), "action:editor")))).row();
        });
    }

    /** The time as it stands, an arrow either way for the day, the hour and the minutes, and the shortcuts. */
    private void time(Ui.TableBuilder body, Editing editing, float width, Localization local) {
        long picked = editing.picked();
        boolean set = picked > 0;
        ZoneId zone = zone();
        Locale language = local != null && local.getLocale() != null ? local.getLocale() : Locale.ENGLISH;

        body.add(Kit.card(width, (content, inner) -> content.add(Kit.centered(set
                ? "[lightgray]" + EventTime.day(picked, zone, language) + "[]\n[accent]" + hourMinute(picked) + "[]"
                : "[lightgray]" + t(local, "event-ui-time-unset") + "[]\n[gray]" + t(local, "event-ui-time-unset-hint")
                + "[]", inner)).row())).row();

        String none = "[gray]—[]";
        body.add(Kit.pager(width, set ? EventTime.date(picked, zone) : none,
                "action:time:" + EventTime.Step.DAY_BACK.id(), "action:time:" + EventTime.Step.DAY_FORTH.id(), null)).row();
        body.add(Kit.pager(width, set ? t(local, "event-ui-time-hours", args("value", twoDigits(EventTime.hour(picked, zone)))) : none,
                "action:time:" + EventTime.Step.HOUR_BACK.id(), "action:time:" + EventTime.Step.HOUR_FORTH.id(), null)).row();
        body.add(Kit.pager(width, set ? t(local, "event-ui-time-minutes", args("value", twoDigits(EventTime.minute(picked, zone)))) : none,
                "action:time:" + EventTime.Step.MINUTE_BACK.id(), "action:time:" + EventTime.Step.MINUTE_FORTH.id(), null)).row();

        List<Kit.Action> shortcuts = new ArrayList<>();
        for (EventTime.Shortcut shortcut : editing.field() == TimeField.START
                ? EventTime.Shortcut.forStart() : EventTime.Shortcut.forEnd()) {
            shortcuts.add(new Kit.Action(t(local, shortcut.key()), "action:time:set:" + shortcut.id()));
        }
        shortcuts.add(new Kit.Action("[lightgray]" + Iconc.cancel + "[] " + t(local, "event-ui-time-clear"),
                "action:time:clear", set));
        body.add(Ui.table(buttons -> {
            buttons.layout(l -> l.padTop(GAP));
            buttons.add(Kit.actions(width, shortcuts));
        })).row();
    }

    private String hourMinute(long time) {
        return twoDigits(EventTime.hour(time, zone())) + ":" + twoDigits(EventTime.minute(time, zone()));
    }

    private static String twoDigits(int value) {
        return value < 10 ? "0" + value : String.valueOf(value);
    }

    private static String mapName(@Nullable MapChoice map, Localization local) {
        if (map == null) {
            return "[scarlet]" + t(local, "event-ui-map-pick") + "[]";
        }
        return blank(map.name())
                ? "[gray]" + t(local, "event-ui-map-none") + "[]"
                : "[white]" + TextWidth.escape(map.name()) + "[]";
    }

    /** The name an event gets when its author leaves the field empty. */
    static String defaultName(Session session) {
        String player = session.data != null && session.data.nickname != null
                ? Strings.stripColors(session.data.nickname).strip() : "";
        return Strings.stripColors(t(locale(session), "event-menu-create-start-default", args("playerName", player)));
    }

    private static boolean blank(@Nullable String text) {
        return text == null || text.isBlank();
    }
}
