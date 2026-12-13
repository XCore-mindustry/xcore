package org.xcore.plugin.ui.menu;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.gen.Iconc;
import org.xcore.plugin.integration.profile.ProfileSection;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.model.AggregatedPlayerStats;
import org.xcore.plugin.model.PlayerStatsOverview;
import org.xcore.plugin.ui.kit.Accent;
import org.xcore.plugin.ui.kit.Kit;
import org.xcore.plugin.ui.kit.Screen;
import org.xcore.plugin.ui.kit.TextWidth;
import org.xcore.plugin.ui.kit.Texts;
import org.xcore.plugin.ui.menu.PlayerProfileUiController.ProfileModel;
import org.xcore.ui.Ui;
import org.xcore.ui.VNode;

import java.text.NumberFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static com.ospx.flubundle.Bundle.args;
import static org.xcore.plugin.ui.kit.Kit.GAP;
import static org.xcore.plugin.ui.kit.Texts.t;

/**
 * The first tab of a profile: who the player is, their games in short with the last matches,
 * and the sections the modes add, such as rating ladders.
 */
@Singleton
@RequiredArgsConstructor
public class ProfileOverviewView {

    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault());

    void render(Ui.TableBuilder body, ProfileModel model, Screen screen, Localization local) {
        float card = screen.card();
        List<VNode> left = new ArrayList<>();
        List<VNode> right = new ArrayList<>();

        // Who this is: the bio, when the account appeared and how long it has played.
        left.add(Kit.card(card, Accent.GOLD, Iconc.players + " " + PlayerProfileView.identity(model, local, card - 2f * Kit.BAND_MARGIN),
                (content, inner) -> {
            String bio = model.description() != null && !model.description().isBlank()
                    ? "[lightgray]\"" + model.description().trim() + "[lightgray]\"[]"
                    : t(local, "player-stats-no-bio");
            content.add(Kit.text(bio, inner)).row();
            content.add(Ui.table(facts -> {
                facts.layout(l -> l.padTop(GAP));
                facts.add(Kit.text(t(local, "player-stats-account-created") + " [white]"
                        + formatTimestamp(model.createdModelTime()) + "[]\n"
                        + t(local, "player-stats-play-time") + " [white]"
                        + Texts.formatDuration(model.totalPlayTime(), local) + "[]", inner));
            })).row();
        }));

        // What the player has done so far: wins out of games, so the rate reads at a glance, and blocks built.
        if (model.isStatsLoading()) {
            left.add(Kit.note(card, t(local, "player-stats-loading")));
        } else if (model.stats() == null || ProfileStatsView.hasNoGames(model.stats())) {
            left.add(Kit.note(card, t(local, "player-stats-no-stats")));
        } else if ("ready".equals(model.stats().status())) {
            AggregatedPlayerStats overall = model.stats().overall();
            NumberFormat nf = Localization.integers(local != null ? local.getLocale() : Locale.ROOT);
            left.add(Kit.card(card, (content, inner) -> content.add(Kit.text(
                    victories(local, nf, overall.gamesWon(), overall.gamesPlayed(), overall.winRatePercent()) + "\n"
                            + t(local, "player-stats-all-modes-hint") + "\n"
                            + t(local, "player-stats-blocks-built") + " [lime]" + nf.format(overall.blocksBuilt()) + "[]",
                    inner)).row()));
        }

        if (!model.isStatsLoading() && model.stats() != null) {
            PlayerStatsOverview stats = model.stats();
            if (stats.updating()) left.add(Kit.note(card, t(local, "player-stats-rebuilding")));
            if ("ready".equals(stats.status()) && stats.detailed() && !ProfileStatsView.hasNoGames(stats)) {
                String participation = t(local, "player-stats-participation",
                        args("left", stats.left(), "streak", stats.streak()));
                if (stats.recent().isEmpty()) {
                    left.add(Kit.note(card, participation));
                } else {
                    // A row a match, then how often the player leaves and how many wins in a row they have now.
                    long now = System.currentTimeMillis();
                    left.add(Kit.card(card, Accent.GRAY, t(local, "player-stats-recent"), (content, inner) -> {
                        for (int i = 0; i < stats.recent().size(); i++) {
                            content.add(recentMatch(stats.recent().get(i), local, inner, i % 2 == 0, now)).row();
                        }
                        content.add(divider(inner)).row();
                        content.add(Kit.centered("[lightgray]" + participation + "[]", inner)).row();
                    }));
                }
            }
        }

        // One card per section the server's modes contribute (rating ladders).
        for (ProfileSection section : ProfileStatsView.renderSections(model, local)) {
            right.add(ProfileStatsView.sectionCard(card, section, true));
        }
        body.add(Kit.columns(screen, left, right)).row();
    }

    static String formatTimestamp(long millis) {
        if (millis <= 0) return "-";
        return DATE_TIME_FORMATTER.format(Instant.ofEpochMilli(millis));
    }


    private static VNode divider(float width) {
        return Ui.image("whiteui", l -> l.width(width).height(1f).padTop(GAP).padBottom(GAP).color(Accent.GRAY.band()));
    }

    private static final float RECENT_MARGIN = 4f;
    private static final float RECENT_ICON = 24f;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM");
    private static final DateTimeFormatter DAY_TIME = DateTimeFormatter.ofPattern("dd.MM HH:mm");
    private static final DateTimeFormatter OLD_DAY = DateTimeFormatter.ofPattern("dd.MM.yy");

    /**
     * The mode's icon, the map with the date under it, and the result against the right edge.
     * The map name comes from the database, so it is escaped.
     */
    private static VNode recentMatch(PlayerStatsOverview.RecentMatch match, Localization local, float width,
                                     boolean shaded, long now) {
        ProfileStatsView.ModeLook mode = ProfileStatsView.ModeLook.of(match.category());
        String outcome = match.outcome() == null ? "not_counted" : match.outcome().toLowerCase(Locale.ROOT);
        String result = switch (outcome) {
            case "win" -> "[lime]";
            case "loss" -> "[scarlet]";
            case "left" -> "[lightgray]";
            default -> "[gray]";
        } + t(local, "player-stats-outcome-" + outcome) + "[]";
        float resultWidth = TextWidth.of(result) + GAP;
        float middle = Math.max(GAP, width - 2f * RECENT_MARGIN - RECENT_ICON - resultWidth);
        String map = match.map() == null || match.map().isBlank()
                ? "[lightgray]" + t(local, mode.key) + "[]"
                : "[white]" + TextWidth.escape(match.map()) + "[]";
        String full = matchDate(match.endedAt(), now, local, true);
        String date = TextWidth.of(full) <= middle ? full : matchDate(match.endedAt(), now, local, false);
        return Ui.table(row -> {
            row.background("whiteui");
            row.margin(RECENT_MARGIN);
            row.layout(l -> l.width(width).color(shaded ? Kit.HEADER : Kit.CARD));
            row.add(Kit.text("[#" + mode.accent.color() + "]" + mode.icon + "[]", RECENT_ICON));
            row.add(Ui.table(place -> {
                place.add(Kit.text(TextWidth.fit(map, middle), middle)).row();
                place.add(Kit.text("[gray]" + date + "[]", middle)).row();
            }));
            row.add(Kit.right(result, resultWidth));
        });
    }

    /** "today 14:05", "06.11 19:40" or "11.10.25"; the short form keeps the time alone for today and the day alone for later. */
    static String matchDate(long endedAt, long now, Localization local, boolean full) {
        if (endedAt <= 0) return "-";
        // The server's zone, as every other date in the profile; the client's zone is not known here.
        ZoneId zone = ZoneId.systemDefault();
        LocalDateTime at = LocalDateTime.ofInstant(Instant.ofEpochMilli(endedAt), zone);
        LocalDate today = LocalDate.ofInstant(Instant.ofEpochMilli(now), zone);
        String time = TIME.format(at);
        if (at.toLocalDate().equals(today)) return full ? t(local, "player-stats-today", args("time", time)) : time;
        if (full && at.toLocalDate().equals(today.minusDays(1))) {
            return t(local, "player-stats-yesterday", args("time", time));
        }
        if (at.getYear() != today.getYear()) return OLD_DAY.format(at);
        return full ? DAY_TIME.format(at) : DAY.format(at);
    }

    /** "Wins: 777 of 1,736 | 45% win rate": the rate next to both numbers it comes from. */
    private static String victories(Localization local, NumberFormat nf, long wins, long games, int winRate) {
        return t(local, "player-stats-victories-value",
                args("wins", nf.format(wins), "games", nf.format(games), "winRate", winRate));
    }
}
