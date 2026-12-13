package org.xcore.plugin.ui.menu.event;

import arc.util.Strings;
import jakarta.inject.Named;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.gen.Iconc;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.model.EventData;
import org.xcore.plugin.model.MapData;
import org.xcore.plugin.service.EventEditorService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.ui.kit.Accent;
import org.xcore.plugin.ui.kit.Kit;
import org.xcore.plugin.ui.kit.Screen;
import org.xcore.plugin.ui.kit.TextWidth;
import org.xcore.plugin.ui.menu.event.EventUiModel.Catalog;
import org.xcore.plugin.ui.menu.event.EventUiModel.Confirm;
import org.xcore.plugin.ui.menu.event.EventUiModel.Details;
import org.xcore.plugin.ui.menu.event.EventUiModel.Tab;
import org.xcore.plugin.ui.menu.event.EventUiModel.Viewer;
import org.xcore.plugin.ui.menu.event.EventUiModel.VoteState;
import org.xcore.ui.Text;
import org.xcore.ui.Ui;
import org.xcore.ui.VImage;
import org.xcore.ui.VNode;

import java.time.Clock;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import static com.ospx.flubundle.Bundle.args;
import static org.xcore.plugin.ui.kit.Kit.GAP;
import static org.xcore.plugin.ui.kit.Texts.locale;
import static org.xcore.plugin.ui.kit.Texts.t;
import static org.xcore.plugin.ui.menu.event.EventUiController.SLOT_LAUNCH;
import static org.xcore.plugin.ui.menu.event.EventUiController.SLOT_LIST;
import static org.xcore.plugin.ui.menu.event.EventUiController.SLOT_NOW;
import static org.xcore.plugin.ui.menu.event.EventUiController.SLOT_PAGER;
import static org.xcore.plugin.ui.menu.event.EventUiController.SLOT_PREVIEW;
import static org.xcore.plugin.ui.menu.event.EventUiController.SLOT_RATING;

/**
 * The screens of the events menu that show events: the list by tabs, with the event that runs
 * and the vote for another above it, and the page of one event with its map, its rating and the
 * way to start it.
 */
@Singleton
@RequiredArgsConstructor
public class EventBrowseView {

    private static final float STRIPE = 4f;
    /** The least room for the likes and the dislikes, right of a row. */
    private static final float VALUE_WIDTH = 52f;
    private static final float GLYPH = 24f;
    /** Edge of the square the map is drawn in; it fits a card of the smallest screen. */
    private static final float PREVIEW_SIZE = 200f;
    private static final String RUNNING = Accent.GREEN.color();
    /** What an event without a description holds in storage. */
    private static final String NO_DESCRIPTION = "Unknown";

    /** In the server's own zone: the times of an event are the ones its staff plans by. */
    @Named("serverZone")
    private final Clock clock;

    private ZoneId zone() {
        return clock.getZone();
    }

    private static void feedback(Ui.TableBuilder window, EventUiModel model, float width) {
        if (!model.feedback().isBlank()) {
            window.add(Kit.feedback(width, model.feedback(), model.success())).row();
        }
    }

    // ------------------------------------------------------------------ list

    VNode listWindow(EventUiModel model, Screen screen, Session session) {
        Localization local = locale(session);
        float width = screen.width();
        float inner = width - 2f * Kit.MARGIN;
        Catalog catalog = model.catalog();
        return Kit.window(window -> {
            window.add(Kit.header(width, TextWidth.fit("[accent]" + Iconc.star + "[] [white]"
                    + t(local, "event-ui-title") + "[]", inner) + "\n" + EventTime.serverTime(clock, inner, local))).row();

            window.slot(screen.slot(SLOT_NOW), slot -> now(slot, model, width, local)).row();

            List<Kit.Tab> tabs = new ArrayList<>();
            for (Tab tab : Tab.values()) {
                tabs.add(new Kit.Tab(tab.glyph(), t(local, tab.key()), "action:tab:" + tab.id(), tab.accent(),
                        tab == catalog.tab()));
            }
            window.add(Kit.tabs(width, "event_tabs", tabs)).row();
            window.add(Kit.line(width, catalog.tab().accent())).row();
            feedback(window, model, width);

            // The parts a turned page changes are slots, so the rest of the window stays as it is.
            window.slot(screen.slot(SLOT_LIST), slot ->
                    slot.add(Kit.pane(screen, list -> rows(list, catalog, screen, local)))).row();
            window.slot(screen.slot(SLOT_PAGER), slot -> slot.add(Kit.pager(width,
                    catalog.page() + " / " + Math.max(catalog.page(), catalog.totalPages()),
                    catalog.page() > 1 ? "action:page:prev" : null,
                    catalog.page() < catalog.totalPages() ? "action:page:next" : null,
                    "action:refresh"))).row();

            List<Kit.Action> actions = new ArrayList<>();
            if (session.canGoBack()) {
                actions.add(new Kit.Action("[lightgray]" + Iconc.left + "[] " + t(local, "back"), "action:back"));
            }
            actions.add(new Kit.Action("[accent]" + Iconc.add + "[] " + t(local, "event-ui-create"), "action:create"));
            window.add(Kit.bar(width, actions)).row();
        });
    }

    /** What is going on right now, above the tabs: the event that runs and the vote for another. */
    private void now(Ui.TableBuilder slot, EventUiModel model, float width, Localization local) {
        EventData active = model.catalog().active();
        VoteState vote = model.vote();
        if (active != null) {
            slot.add(nowRow("action:active", width, RUNNING,
                    "[#" + RUNNING + "]" + Iconc.play + " " + t(local, "event-ui-now-running") + "[]",
                    name(active, local))).row();
        }
        if (vote.forEvent()) {
            slot.add(nowRow("action:voted", width, Accent.GOLD.color(),
                    "[accent]" + Iconc.players + " " + t(local, "event-ui-now-vote") + " "
                            + vote.votes() + " / " + vote.required() + "[]",
                    "[white]" + vote.eventName() + "[]")).row();
        }
    }

    private static VNode nowRow(String action, float width, String color, String label, String name) {
        return Kit.row(action, width, false, true, (row, inner) -> {
            float rest = inner - STRIPE - GAP - GAP - GLYPH;
            row.image("whiteui", l -> l.width(STRIPE).growY().padRight(GAP).color(color));
            row.add(Ui.labelWrap(Text.raw(TextWidth.fit(label, rest) + "\n" + TextWidth.fit(name, rest)),
                    l -> l.width(rest).padRight(GAP)));
            row.label(Text.raw("[lightgray]" + Iconc.right + "[]"), l -> l.width(GLYPH));
        });
    }

    private void rows(Ui.TableBuilder list, Catalog catalog, Screen screen, Localization local) {
        float width = screen.cards();
        if (!catalog.loaded()) {
            list.add(Kit.note(width, Strings.stripColors(t(local, "map-ui-loading")))).row();
            return;
        }
        if (catalog.events().isEmpty()) {
            list.add(Kit.note(width, t(local, "event-ui-empty-" + catalog.tab().id()))).row();
            return;
        }
        for (int i = 0; i < catalog.events().size(); i++) {
            list.add(row(i, catalog.events().get(i), screen, local)).row();
        }
    }

    /** An event of the list; pressing it opens the event. */
    private VNode row(int index, EventData event, Screen screen, Localization local) {
        String title = (event.isMajor ? "[#" + Accent.GOLD.color() + "]" + Iconc.star + "[] " : "")
                + name(event, local);
        String votes = event.like > 0 || event.dislike > 0
                ? "[green]+" + event.like + "[]\n[scarlet]-" + event.dislike + "[]" : "";
        // Wide enough for the numbers it holds: an event a thousand players liked is not cut to "+1…".
        float value = Math.max(VALUE_WIDTH, (float) Math.ceil(TextWidth.of(votes)));
        return Kit.row("action:event:" + index, screen.cards(), false, true, (row, inner) -> {
            float rest = inner - STRIPE - GAP - GAP - value;
            row.image("whiteui", l -> l.width(STRIPE).growY().padRight(GAP).color(accent(event).color()));
            row.add(Ui.labelWrap(Text.raw(TextWidth.fit(title, rest) + "\n" + TextWidth.fit(state(event, local), rest)),
                    l -> l.width(rest).padRight(GAP)));
            row.add(Kit.right(votes, value));
        });
    }

    // ------------------------------------------------------------------ event

    VNode detailsWindow(EventUiModel model, Details details, Screen screen, Session session) {
        Localization local = locale(session);
        float width = screen.width();
        float inner = width - 2f * Kit.MARGIN;
        EventData event = details.event();
        return Kit.window(window -> {
            List<String> marks = new ArrayList<>();
            marks.add(state(event, local));
            if (event.isMajor) {
                marks.add("[#" + Accent.GOLD.color() + "]" + Iconc.star + " " + t(local, "event-ui-major") + "[]");
            }
            if (event.isTemporary) {
                marks.add("[lightgray]" + t(local, "event-ui-temporary") + "[]");
            }
            window.add(Kit.header(width, TextWidth.fit(name(event, local), inner) + "\n"
                    + TextWidth.fit(String.join(" [gray]·[] ", marks), inner))).row();
            window.add(Kit.line(width, accent(event))).row();
            feedback(window, model, width);

            Kit.body(window, screen, body -> body.add(Kit.columns(screen,
                    List.of(aboutCard(details, screen.card(), local), mapCard(details, screen, local)),
                    List.of(ratingCard(details, screen, local), launchCard(model, details, screen, local)))).row());

            List<Kit.Action> actions = new ArrayList<>();
            actions.add(new Kit.Action("[lightgray]" + Iconc.left + "[] " + t(local, "event-ui-to-list"), "action:list"));
            if (EventEditorService.canEdit(event, model.viewer().editor())) {
                actions.add(new Kit.Action("[accent]" + Iconc.pencil + "[] " + t(local, "event-ui-edit"), "action:edit"));
            }
            window.add(Kit.bar(width, actions)).row();
        });
    }

    private VNode aboutCard(Details details, float width, Localization local) {
        EventData event = details.event();
        return Kit.card(width, Accent.BLUE, Iconc.info + " " + t(local, "event-ui-about"), (content, inner) -> {
            String description = description(event.description);
            content.add(Kit.text(description.isEmpty()
                    ? "[gray]" + t(local, "event-ui-no-description") + "[]"
                    : "[white]" + TextWidth.breakWords(description, inner) + "[]", inner)).row();

            List<String> facts = new ArrayList<>();
            if (!details.author().isBlank()) {
                facts.add(t(local, "event-ui-author", args("author", "[white]" + details.author() + "[]")));
            }
            if (event.createdModelTime > 0) {
                facts.add(t(local, "event-ui-created", args("date", EventTime.date(event.createdModelTime, zone()))));
            }
            if (!facts.isEmpty()) {
                content.add(Ui.labelWrap(Text.raw("[lightgray]" + TextWidth.breakWords(String.join("\n", facts), inner) + "[]"),
                        l -> l.width(inner).padTop(GAP))).row();
            }
        });
    }

    private VNode mapCard(Details details, Screen screen, Localization local) {
        EventData event = details.event();
        MapData map = details.map();
        return Kit.card(screen.card(), Accent.GOLD, Iconc.map + " " + t(local, "event-ui-map-schedule"), (content, inner) -> {
            content.slot(screen.slot(SLOT_PREVIEW), slot -> preview(slot, details, inner, local)).row();

            String name = map == null || map.name == null || map.name.isBlank()
                    ? "[gray]" + t(local, "event-ui-map-none") + "[]"
                    : "[white]" + TextWidth.escape(map.name) + "[]";
            String author = map == null || map.author == null || map.author.isBlank() ? ""
                    : "\n" + TextWidth.fit("[lightgray]" + TextWidth.escape(Strings.stripColors(map.author)) + "[]", inner);
            content.add(Ui.labelWrap(Text.raw(TextWidth.fit(name, inner) + author),
                    l -> l.width(inner).padTop(map == null ? 0f : GAP))).row();

            List<String> times = new ArrayList<>();
            times.add(t(local, "event-ui-planned-start", args("time", EventTime.shown(event.plannedStartTime, zone(), local))));
            times.add(t(local, "event-ui-planned-end", args("time", EventTime.shown(event.plannedEndTime, zone(), local))));
            if (event.startTime > 0) {
                times.add(t(local, "event-ui-started", args("time", EventTime.shown(event.startTime, zone(), local))));
            }
            if (event.isFinished && event.endTime > 0) {
                times.add(t(local, "event-ui-ended", args("time", EventTime.shown(event.endTime, zone(), local))));
            }
            content.add(Ui.labelWrap(Text.raw("[lightgray]" + String.join("\n", times) + "[]"),
                    l -> l.width(inner).padTop(GAP))).row();

            if (map != null) {
                content.add(Ui.table(open -> {
                    open.layout(l -> l.padTop(GAP));
                    open.add(Kit.button(new Kit.Action("[accent]" + Iconc.map + "[] " + t(local, "event-ui-open-map"),
                            "action:map"), inner));
                })).row();
            }
        });
    }

    private static void preview(Ui.TableBuilder slot, Details details, float inner, Localization local) {
        slot.layout(l -> l.width(inner));
        if (details.map() == null) {
            return;
        }
        if (details.preview() != null) {
            // A map is rarely square: the picture keeps its shape inside the square.
            slot.image(details.preview(), l -> l.scaling(VImage.SCALING_FIT).width(PREVIEW_SIZE).height(PREVIEW_SIZE));
            return;
        }
        String note = Strings.stripColors(t(local, details.previewLoading() ? "map-ui-loading" : "map-ui-no-preview"));
        slot.add(Ui.table(empty -> {
            empty.background("whiteui");
            empty.layout(l -> l.width(PREVIEW_SIZE).height(PREVIEW_SIZE).color(Kit.INSET));
            empty.add(Kit.centered("[gray]" + Iconc.image + "\n" + note + "[]", PREVIEW_SIZE - 2f * Kit.PAD));
        }));
    }

    private VNode ratingCard(Details details, Screen screen, Localization local) {
        EventData event = details.event();
        return Kit.card(screen.card(), Accent.GREEN, Iconc.up + " " + t(local, "event-ui-rating"), (content, inner) ->
                content.slot(screen.slot(SLOT_RATING), slot -> {
                    slot.layout(l -> l.width(inner));
                    boolean liked = Boolean.TRUE.equals(details.ownVote());
                    boolean disliked = Boolean.FALSE.equals(details.ownVote());
                    slot.add(Kit.actions(inner, List.of(
                            new Kit.Action((liked ? "[green]" + Iconc.ok : "[lightgray]" + Iconc.up) + " "
                                    + t(local, "map-ui-btn-like", args("count", event.like)) + "[]", "action:like"),
                            new Kit.Action((disliked ? "[scarlet]" + Iconc.ok : "[lightgray]" + Iconc.down) + " "
                                    + t(local, "map-ui-btn-dislike", args("count", event.dislike)) + "[]",
                                    "action:dislike")))).row();
                }).row());
    }

    private VNode launchCard(EventUiModel model, Details details, Screen screen, Localization local) {
        return Kit.card(screen.card(), Accent.ORANGE, Iconc.play + " " + t(local, "event-ui-launch"), (content, inner) ->
                content.slot(screen.slot(SLOT_LAUNCH), slot -> {
                    slot.layout(l -> l.width(inner));
                    launch(slot, model, details, inner, local);
                }).row());
    }

    /** How the event stands with being started, and what the viewer can do about it. */
    private void launch(Ui.TableBuilder slot, EventUiModel model, Details details, float inner, Localization local) {
        EventData event = details.event();
        VoteState vote = model.vote();
        Viewer viewer = model.viewer();
        Kit.Action no = new Kit.Action(t(local, "cancel"), "action:confirm:cancel");
        List<Kit.Action> actions = new ArrayList<>();
        String status;
        if (event.isActive) {
            status = "[#" + RUNNING + "]" + t(local, "event-ui-launch-active") + "[]";
            if (viewer.stopEvents() && details.confirm() == Confirm.STOP) {
                actions.add(new Kit.Action("[scarlet]" + Iconc.warning + " " + t(local, "event-ui-stop-confirm") + "[]",
                        "action:stop"));
                actions.add(no);
            } else if (viewer.stopEvents()) {
                actions.add(new Kit.Action("[scarlet]" + Iconc.cancel + "[] " + t(local, "event-ui-stop"), "action:stop"));
            }
        } else if (vote.isFor(event)) {
            status = "[accent]" + t(local, "event-ui-launch-voting",
                    args("votes", vote.votes(), "required", vote.required())) + "[]";
            if (viewer.cancelVotes()) {
                actions.add(new Kit.Action("[scarlet]" + Iconc.cancel + "[] " + t(local, "event-ui-stop-vote"),
                        "action:stop_vote"));
            }
        } else if (vote.running()) {
            status = "[lightgray]" + t(local, "event-ui-launch-busy") + "[]";
        } else {
            status = "[lightgray]" + t(local, event.isFinished ? "event-ui-launch-again" : "event-ui-launch-hint") + "[]";
            if (viewer.forceVotes() && details.confirm() == Confirm.FORCE) {
                actions.add(new Kit.Action("[scarlet]" + Iconc.warning + " " + t(local, "event-ui-force-confirm") + "[]",
                        "action:force"));
                actions.add(no);
            } else {
                actions.add(new Kit.Action("[accent]" + Iconc.play + "[] " + t(local, "event-ui-vote"), "action:vote"));
                if (viewer.forceVotes()) {
                    actions.add(new Kit.Action("[scarlet]" + Iconc.admin + "[] " + t(local, "event-ui-force"),
                            "action:force"));
                }
            }
        }
        slot.add(Kit.text(status, inner)).row();
        if (!actions.isEmpty()) {
            slot.add(Ui.table(buttons -> {
                buttons.layout(l -> l.padTop(GAP));
                buttons.add(Kit.actions(inner, actions));
            })).row();
        }
    }

    /** The name of an event as its author wrote it, colours and all. */
    private static String name(EventData event, Localization local) {
        String name = event.name == null ? "" : event.name.replace('\n', ' ').strip();
        return "[white]" + (name.isEmpty() ? t(local, "event-menu-event") : name) + "[]";
    }

    private static String description(@Nullable String description) {
        String text = description == null ? "" : description.strip();
        return NO_DESCRIPTION.equals(text) ? "" : text;
    }

    private static Accent accent(EventData event) {
        if (event.isActive) return Accent.GREEN;
        if (event.isFinished) return Accent.GRAY;
        return event.isMajor ? Accent.GOLD : Accent.BLUE;
    }

    /** Where the event stands, in a few words: "Running until 16.10 21:00", "16.10 18:00", "Finished 02.10.2026". */
    private String state(EventData event, Localization local) {
        if (event.isActive) {
            return "[#" + RUNNING + "]" + (event.isTemporary && event.plannedEndTime > 0
                    ? t(local, "event-ui-state-active-until", args("time", EventTime.brief(event.plannedEndTime, zone())))
                    : t(local, "event-ui-state-active")) + "[]";
        }
        if (event.isFinished) {
            return "[gray]" + (event.endTime > 0
                    ? t(local, "event-ui-state-finished-at", args("date", EventTime.date(event.endTime, zone())))
                    : t(local, "event-ui-state-finished")) + "[]";
        }
        return event.plannedStartTime > 0
                ? "[lightgray]" + EventTime.brief(event.plannedStartTime, zone()) + "[]"
                : "[gray]" + t(local, "event-ui-state-unscheduled") + "[]";
    }
}
