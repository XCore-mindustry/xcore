package org.xcore.plugin.ui.menu.map;

import arc.util.Strings;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.gen.Iconc;
import mindustry.maps.Map;
import org.jspecify.annotations.Nullable;
import org.xcore.plugin.model.MapDiscordUpload;
import org.xcore.plugin.service.map.MapCatalogService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.ui.kit.Accent;
import org.xcore.plugin.ui.kit.Kit;
import org.xcore.plugin.ui.kit.Screen;
import org.xcore.plugin.ui.kit.TextWidth;
import org.xcore.ui.Text;
import org.xcore.ui.Ui;
import org.xcore.ui.VImage;
import org.xcore.ui.VNode;

import java.util.ArrayList;
import java.util.List;

import static com.ospx.flubundle.Bundle.args;
import static org.xcore.plugin.ui.kit.Kit.FIELD_HEIGHT;
import static org.xcore.plugin.ui.kit.Kit.GAP;
import static org.xcore.plugin.ui.kit.Kit.GLYPH_BUTTON;
import static org.xcore.plugin.ui.kit.Kit.MARGIN;
import static org.xcore.plugin.ui.kit.Kit.PAD;
import static org.xcore.plugin.ui.kit.Kit.TAB_GAP;
import static org.xcore.plugin.ui.kit.Texts.t;
import static org.xcore.plugin.ui.menu.map.MapUiController.SLOT_MAP_TABLE;
import static org.xcore.plugin.ui.menu.map.MapUiController.SLOT_PREVIEW;
import static org.xcore.plugin.ui.menu.map.MapUiController.SLOT_REPUTATION;
import static org.xcore.plugin.ui.menu.map.MapUiController.SLOT_RTV;

/**
 * The two screens of the maps menu: the list of the server's maps with a search above it, and
 * the page of one map with its picture, its numbers, the vote to play it and the players' votes.
 */
@Singleton
@RequiredArgsConstructor
public class MapUiView {

    /** Edge of the square the preview is drawn in; it fits a card of the smallest screen. */
    private static final float PREVIEW_SIZE = 200f;

    private final MapCatalogService catalog;

    // ------------------------------------------------------------------ browser

    VNode browser(MapUiModel model, Screen screen, Session session) {
        float width = screen.width();
        return Kit.window(window -> {
            window.add(Kit.header(width, "[accent]" + Iconc.map + "[] [white]" + t(session, "map-maps") + "[]\n"
                    + t(session, "map-ui-total", args("count", model.totalMapsCount())))).row();
            window.add(Kit.line(width, Accent.GOLD)).row();
            window.add(search(model, width, session)).row();

            // The list and its pager change together; the field above them keeps what is typed.
            window.slot(screen.slot(SLOT_MAP_TABLE), slot -> {
                slot.add(Kit.pane(screen, body -> maps(body, model, screen, session))).row();
                slot.add(Kit.pager(width, model.page() + " / " + model.totalPages(),
                        model.page() > 1 ? "action:page:prev" : null,
                        model.page() < model.totalPages() ? "action:page:next" : null,
                        null)).row();
            }).row();
        });
    }

    /** The field and a button beside it: a phone's keyboard has no key that sends the search. */
    private VNode search(MapUiModel model, float width, Session session) {
        float field = width - GLYPH_BUTTON - TAB_GAP;
        return Ui.table(bar -> {
            bar.layout(l -> l.padBottom(GAP));
            bar.field("field_search", f -> f
                    .value(model.searchQuery())
                    .hint(Strings.stripColors(t(session, "map-ui-search-hint")))
                    .enter("action:search")
                    .layout(l -> l.width(field).height(FIELD_HEIGHT).padRight(TAB_GAP)));
            bar.button(Text.raw("[accent]" + Iconc.zoom + "[]"), "action:search", b -> b
                    .style("flatBordert")
                    .layout(l -> l.width(GLYPH_BUTTON).height(FIELD_HEIGHT)));
        });
    }

    private void maps(Ui.TableBuilder body, MapUiModel model, Screen screen, Session session) {
        if (model.displayedMaps().isEmpty()) {
            body.add(Kit.note(screen.cards(), Strings.stripColors(t(session, "map-ui-no-maps-found")))).row();
            return;
        }
        List<VNode> rows = new ArrayList<>();
        for (MapUiModel.MapSummary map : model.displayedMaps()) {
            rows.add(Kit.row("action:select_map:" + map.id(), screen.card(), map.isCurrent(), true,
                    (row, inner) -> row.add(Kit.text(rowText(map, inner), inner))));
        }
        body.add(Kit.columns(screen, rows)).row();
    }

    /** A map in two lines: its name, then its size, votes and author. The map being played is marked. */
    static String rowText(MapUiModel.MapSummary map, float width) {
        String name = (map.isCurrent() ? "[accent]" + Iconc.play + " " : "[white]") + map.name() + "[]";
        String votes = map.likes() > 0 || map.dislikes() > 0
                ? " [green]+" + map.likes() + "[] [scarlet]-" + map.dislikes() + "[]"
                : "";
        String about = "[gray]" + map.width() + "x" + map.height() + "[]" + votes
                + " [gray]·[] [lightgray]" + Strings.stripColors(map.author()) + "[]";
        return TextWidth.fit(name, width) + "\n" + TextWidth.fit(about, width);
    }

    // ------------------------------------------------------------------ details

    /**
     * @param installed  the map's file on this server, which tells whose upload it was
     * @param offersEvent whether the map gets a button that starts an event for it
     */
    VNode details(MapUiModel model, Screen screen, Session session, @Nullable Map installed, boolean offersEvent) {
        float width = screen.width();
        float text = width - 2f * MARGIN;
        MapDiscordUpload upload = catalog.discordUploadFor(installed);
        return Kit.window(window -> {
            String authorKey = upload != null ? "map-upload-file-author" : "map-ui-by";
            String author = Strings.stripColors(t(session, authorKey, args("author", Strings.stripColors(model.mapAuthor()))));
            String mode = Strings.stripColors(t(session, "map-ui-mode", args("mode", model.gamemodeName())));
            window.add(Kit.header(width,
                    TextWidth.fit("[accent]" + Iconc.map + "[] [white]" + model.mapName() + "[]", text) + "\n"
                            + TextWidth.fit("[lightgray]" + author + " · " + mode + "[]", text))).row();
            window.add(Kit.line(width, Accent.GOLD)).row();

            Kit.body(window, screen, body -> body.add(Kit.columns(screen,
                    List.of(previewCard(model, screen, session), aboutCard(model, screen.card(), session, upload)),
                    List.of(rtvCard(model, screen, session), communityCard(model, screen, session),
                            durationCard(model, screen.card(), session), popularityCard(model, screen.card(), session)))).row());

            List<Kit.Action> actions = new ArrayList<>();
            actions.add(new Kit.Action(Iconc.left + " " + t(session, "map-maps-back"), "action:back_to_list"));
            if (offersEvent) {
                actions.add(new Kit.Action("[accent]" + Iconc.add + "[] "
                        + Strings.stripColors(t(session, "event-menu-create-start-map")), "action:create_event"));
            }
            window.add(Ui.table(bar -> {
                bar.layout(l -> l.padTop(GAP));
                bar.add(Kit.actions(width, actions));
            })).row();
        });
    }

    private VNode previewCard(MapUiModel model, Screen screen, Session session) {
        return Kit.card(screen.card(), (content, inner) ->
                content.slot(screen.slot(SLOT_PREVIEW), slot -> {
                    slot.layout(l -> l.width(inner));
                    if (model.previewTextureRegion() != null) {
                        // A map is rarely square: the picture keeps its shape inside the square.
                        slot.image(model.previewTextureRegion(),
                                l -> l.scaling(VImage.SCALING_FIT).width(PREVIEW_SIZE).height(PREVIEW_SIZE));
                        return;
                    }
                    String note = model.previewLoading() ? t(session, "map-ui-loading") : t(session, "map-ui-no-preview");
                    slot.add(Ui.table(empty -> {
                        empty.background("whiteui");
                        empty.layout(l -> l.width(PREVIEW_SIZE).height(PREVIEW_SIZE).color(Kit.INSET));
                        empty.add(Kit.centered("[gray]" + Iconc.image + "[]\n" + note, PREVIEW_SIZE - 2f * PAD));
                    }));
                }).row());
    }

    private VNode aboutCard(MapUiModel model, float width, Session session, @Nullable MapDiscordUpload upload) {
        return Kit.card(width, Accent.GOLD, Iconc.info + " " + t(session, "map-ui-about-title"), (content, inner) -> {
            String description = model.mapDescription() == null || model.mapDescription().isBlank()
                    ? t(session, "map-ui-no-description")
                    : t(session, "map-ui-description", args("description", model.mapDescription()));
            content.add(Kit.text(String.join("\n",
                    t(session, "map-ui-dimensions", args("width", model.width(), "height", model.height())),
                    t(session, "map-ui-total-plays", args("played", model.playedTimes(), "playedYear", model.playedTimesYear())),
                    t(session, "map-ui-last-played", args("lastPlayed", model.lastPlayedFormatted())),
                    description), inner)).row();
            if (upload != null) {
                content.add(Kit.text(TextWidth.breakWords(
                        MapUploadText.format(session.locale(), upload, model.isAdmin()), inner), inner)).row();
            }
        });
    }

    /** The vote for this map: how it stands while one runs, and the buttons that start or join it. */
    private VNode rtvCard(MapUiModel model, Screen screen, Session session) {
        return Kit.card(screen.card(), Accent.ORANGE, Iconc.refresh + " " + t(session, "map-ui-rtv-title"), (content, inner) ->
                content.slot(screen.slot(SLOT_RTV), slot -> {
                    slot.layout(l -> l.width(inner));
                    List<Kit.Action> actions = new ArrayList<>();
                    if (model.rtvActive()) {
                        slot.add(Ui.table(status -> {
                            status.layout(l -> l.padBottom(GAP));
                            status.add(Kit.centered(t(session, "map-ui-rtv-active-status", args(
                                    "votes", model.rtvVotes(),
                                    "required", model.rtvVotesRequired(),
                                    "seconds", model.rtvRemainingSeconds())), inner));
                        })).row();
                        actions.add(new Kit.Action("[accent]" + Iconc.ok + " " + t(session, "map-ui-rtv-vote-yes") + "[]", "action:rtv"));
                    } else {
                        actions.add(new Kit.Action("[accent]" + Iconc.play + " " + t(session, "map-ui-rtv-start") + "[]", "action:rtv"));
                    }
                    // An admin changes the map at once, on the second press.
                    if (model.isAdmin()) {
                        actions.add(model.adminForceConfirming()
                                ? new Kit.Action("[scarlet]" + Iconc.warning + " " + t(session, "map-ui-admin-rtv-confirm") + "[]", "action:admin_rtv")
                                : new Kit.Action("[scarlet]" + Iconc.admin + " " + t(session, "map-ui-admin-rtv") + "[]", "action:admin_rtv"));
                    }
                    for (int i = 0; i < actions.size(); i++) {
                        Kit.Action action = actions.get(i);
                        boolean last = i == actions.size() - 1;
                        slot.add(Ui.table(line -> {
                            line.layout(l -> l.padBottom(last ? 0f : TAB_GAP));
                            line.add(Kit.button(action, inner));
                        })).row();
                    }
                }).row());
    }

    /** What players think of the map, and the player's own vote on it. */
    private VNode communityCard(MapUiModel model, Screen screen, Session session) {
        return Kit.card(screen.card(), Accent.GREEN, Iconc.players + " " + t(session, "map-ui-col-community"), (content, inner) ->
                content.slot(screen.slot(SLOT_REPUTATION), slot -> {
                    slot.layout(l -> l.width(inner));
                    String score = (model.reputation() > 0 ? "+" : "") + model.reputation();
                    slot.add(Ui.table(numbers -> {
                        numbers.layout(l -> l.padBottom(GAP));
                        numbers.add(Kit.text(t(session, "map-ui-community-approval", args("rate", model.approvalRatePercent()))
                                + "\n" + t(session, "map-ui-popularity-score", args("value", score)), inner));
                    })).row();

                    // The votes cannot be given until the map's record is read.
                    boolean ready = model.resolvedDetails() != null;
                    boolean liked = Boolean.TRUE.equals(model.playerVote());
                    boolean disliked = Boolean.FALSE.equals(model.playerVote());
                    slot.add(Kit.actions(inner, List.of(
                            new Kit.Action((liked ? "[green]" + Iconc.ok : "[lightgray]" + Iconc.up) + " "
                                    + t(session, "map-ui-btn-like", args("count", model.likes())) + "[]", "action:like", ready),
                            new Kit.Action((disliked ? "[scarlet]" + Iconc.ok : "[lightgray]" + Iconc.down) + " "
                                    + t(session, "map-ui-btn-dislike", args("count", model.dislikes())) + "[]", "action:dislike", ready)))).row();
                }).row());
    }

    private VNode durationCard(MapUiModel model, float width, Session session) {
        return Kit.card(width, Accent.BLUE, Iconc.play + " " + t(session, "map-ui-col-duration"), (content, inner) ->
                content.add(Kit.text(String.join("\n",
                        t(session, "map-ui-duration-min", args("value", model.minGameTime())),
                        t(session, "map-ui-duration-avg", args("value", model.avgGameTime())),
                        t(session, "map-ui-duration-max", args("value", model.maxGameTime()))), inner)).row());
    }

    private VNode popularityCard(MapUiModel model, float width, Session session) {
        return Kit.card(width, Accent.PURPLE, Iconc.chartBar + " " + t(session, "map-ui-col-popularity"), (content, inner) ->
                content.add(Kit.text(String.join("\n",
                        t(session, "map-ui-popularity-pop", args("value", String.format("%.1f", model.popularity()))),
                        t(session, "map-ui-popularity-interest", args("value", String.format("%.1f", model.interest())))), inner)).row());
    }
}
