package org.xcore.plugin.ui.menu;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.gen.Iconc;
import org.xcore.plugin.integration.profile.ProfileSection;
import org.xcore.plugin.integration.profile.ProfileSectionView;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.model.AggregatedPlayerStats;
import org.xcore.plugin.model.ModeStatsSummary;
import org.xcore.plugin.model.PlayerStatsOverview;
import org.xcore.plugin.ui.kit.Accent;
import org.xcore.plugin.ui.kit.Kit;
import org.xcore.plugin.ui.kit.Screen;
import org.xcore.plugin.ui.kit.TextWidth;
import org.xcore.plugin.ui.menu.PlayerProfileUiController.ProfileModel;
import org.xcore.ui.Ui;
import org.xcore.ui.VNode;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static com.ospx.flubundle.Bundle.args;
import static org.xcore.plugin.ui.kit.Kit.GAP;
import static org.xcore.plugin.ui.kit.Texts.t;

/**
 * The statistics tab of a profile: every mode together, a card per mode with its figures, the
 * sections the modes add in short, and the blocks built. The overview borrows its mode looks
 * and section cards.
 */
@Singleton
@RequiredArgsConstructor
public class ProfileStatsView {

    private static final String SEPARATOR = "  [darkgray]|[]  ";

    void render(Ui.TableBuilder body, ProfileModel model, Screen screen, Localization local) {
        if (model.isStatsLoading()) {
            body.add(Kit.note(screen.cards(), t(local, "player-stats-loading"))).row();
            return;
        }
        // A ready projection being recalculated still shows its last figures, but says they are about to change.
        if (model.stats() != null && "ready".equals(model.stats().status()) && model.stats().updating()) {
            body.add(Kit.note(screen.cards(), t(local, "player-stats-rebuilding"))).row();
        }
        if (model.stats() == null || hasNoGames(model.stats())) {
            body.add(Kit.note(screen.cards(), t(local, "player-stats-no-stats"))).row();
            return;
        }
        if (!"ready".equals(model.stats().status())) {
            body.add(Kit.note(screen.cards(), t(local, "player-stats-rebuilding"))).row();
            return;
        }
        float card = screen.card();
        NumberFormat nf = Localization.integers(local != null ? local.getLocale() : Locale.ROOT);
        PlayerStatsOverview overview = model.stats();
        AggregatedPlayerStats overall = overview.overall();
        boolean detailed = overview.detailed();

        // Every mode together, then what a win means where it is not simply winning.
        List<Kit.Tile> tiles = new ArrayList<>(List.of(
                Kit.Tile.number(nf.format(overall.gamesPlayed()), t(local, "player-stats-tile-games")),
                Kit.Tile.number(nf.format(overall.gamesWon()) + " · " + overall.winRatePercent() + "%",
                        t(local, "player-stats-tile-wins"))));
        if (detailed) {
            tiles.add(Kit.Tile.number(nf.format(overview.left()), t(local, "player-stats-tile-left")));
            tiles.add(Kit.Tile.number(hours(overview.playMs(), nf, local), t(local, "player-stats-tile-time")));
        }
        Kit.tiles(body, screen, Accent.GOLD, tiles);
        body.add(Ui.table(hint -> {
            hint.layout(l -> l.padBottom(GAP));
            hint.add(Kit.centered("[gray]" + t(local, "player-stats-win-hint") + "[]", screen.cards()));
        })).row();

        // The rating ladders in short (the overview has the rest), a card per mode with all of its figures, the blocks.
        List<VNode> cards = new ArrayList<>();
        List<Integer> heights = new ArrayList<>();
        for (ProfileSection section : renderSections(model, local)) {
            cards.add(sectionCard(card, section, false));
            heights.add(3);
        }

        ModeStatsSummary pvp = overview.pvp();
        if (pvp.hasData()) {
            List<Fact> facts = new ArrayList<>();
            facts.add(fact(local, "games", nf.format(pvp.gamesPlayed())));
            facts.add(fact(local, "wins", rate(nf, pvp.gamesWon(), pvp.winRatePercent())));
            participation(facts, pvp, detailed, nf, local);
            addFacts(cards, heights, card, ModeLook.PVP, facts, local);
        }
        ModeStatsSummary survival = overview.survival();
        if (survival.hasData()) {
            List<Fact> facts = new ArrayList<>();
            facts.add(fact(local, "games", nf.format(survival.gamesPlayed())));
            if (detailed) facts.add(fact(local, "completed", nf.format(survival.gamesPlayed() - survival.left())
                    + " [gray]/ " + nf.format(survival.gamesPlayed()) + "[]"));
            facts.add(fact(local, "last-wave", rate(nf, survival.gamesWon(), survival.winRatePercent())));
            if (survival.bestWave() > 0) facts.add(fact(local, "waves", "[lime]" + nf.format(survival.bestWave())
                    + "[] · " + nf.format(survival.averageWave())));
            participation(facts, survival, detailed, nf, local);
            addFacts(cards, heights, card, ModeLook.SURVIVAL, facts, local);
        }
        ModeStatsSummary hexed = overview.hexed();
        if (hexed.hasData()) {
            List<Fact> facts = new ArrayList<>();
            facts.add(fact(local, "games", nf.format(hexed.gamesPlayed())));
            facts.add(fact(local, "firsts", rate(nf, hexed.gamesWon(), hexed.winRatePercent())));
            if (hexed.bestPlacement() > 0) facts.add(fact(local, "best-place", "[accent]#" + hexed.bestPlacement()
                    + "[] · " + nf.format(hexed.top3Finishes())));
            participation(facts, hexed, detailed, nf, local);
            addFacts(cards, heights, card, ModeLook.HEXED, facts, local);
        }
        // Tower defence is endless, so the waves held are its result; wins would only ever be zero.
        ModeStatsSummary towerDefense = overview.towerDefense();
        if (towerDefense.hasData()) {
            List<Fact> facts = new ArrayList<>();
            facts.add(fact(local, "games", nf.format(towerDefense.gamesPlayed())));
            if (towerDefense.bestWave() > 0) facts.add(fact(local, "waves", "[lime]" + nf.format(towerDefense.bestWave())
                    + "[] · " + nf.format(towerDefense.averageWave())));
            participation(facts, towerDefense, detailed, nf, local);
            addFacts(cards, heights, card, ModeLook.TOWER_DEFENSE, facts, local);
        }
        ModeStatsSummary rvsb = overview.rvsb();
        if (rvsb.hasData()) {
            List<Fact> facts = new ArrayList<>();
            facts.add(fact(local, "games", nf.format(rvsb.gamesPlayed())));
            facts.add(fact(local, "wins", rate(nf, rvsb.gamesWon(), rvsb.winRatePercent())));
            participation(facts, rvsb, detailed, nf, local);
            addFacts(cards, heights, card, ModeLook.RVSB, facts, local);
        }
        long otherGames = overview.otherGamesPlayed();
        if (otherGames > 0) {
            long otherWins = overview.otherGamesWon();
            List<Fact> facts = new ArrayList<>();
            facts.add(fact(local, "games", nf.format(otherGames)));
            facts.add(fact(local, "wins", rate(nf, otherWins, Math.round(otherWins * 100f / otherGames))));
            long otherMs = overview.otherPlayMs();
            if (detailed && otherMs > 0) facts.add(fact(local, "time", hours(otherMs, nf, local)));
            addFacts(cards, heights, card, ModeLook.EVENT, facts, local);
        }

        // What was built and taken apart; only the legacy reader counts destroyed blocks and units.
        List<Fact> blocks = new ArrayList<>(List.of(
                fact(local, "built", "[lime]" + nf.format(overall.blocksBuilt()) + "[]"),
                fact(local, "deconstructed", "[orange]" + nf.format(overall.blocksDeconstructed()) + "[]")));
        if (!detailed) {
            blocks.add(fact(local, "destroyed", "[scarlet]" + nf.format(overall.blocksDestroyed()) + "[]"));
            if (overall.unitsProduced() > 0 || overall.unitsDestroyed() > 0) {
                blocks.add(fact(local, "units-produced", "[sky]" + nf.format(overall.unitsProduced()) + "[]"));
                blocks.add(fact(local, "units-lost", "[scarlet]" + nf.format(overall.unitsDestroyed()) + "[]"));
            }
        }
        cards.add(Kit.card(card, Accent.BLUE, Iconc.hammer + " " + t(local, "player-stats-building"), (content, inner) -> {
            for (Fact fact : blocks) content.add(factRow(fact, inner)).row();
            if (!detailed) content.add(Kit.text(renderBlockRatioBar(overall.blocksBuilt(), overall.blocksDeconstructed(),
                    overall.blocksDestroyed(), 10) + "  " + t(local, "player-stats-ratio-legend"), inner)).row();
        }));
        heights.add(2 + blocks.size() + (detailed ? 0 : 1));

        body.add(balanced(screen, cards, heights)).row();
    }

    /** How a stats category is shown: its icon, colour and name. */
    enum ModeLook {
        PVP(Iconc.modePvp, Accent.RED, "player-stats-mode-pvp"),
        SURVIVAL(Iconc.defense, Accent.GREEN, "player-stats-mode-survival"),
        HEXED(Iconc.star, Accent.PURPLE, "player-stats-mode-hexed"),
        TOWER_DEFENSE(Iconc.turret, Accent.TEAL, "player-stats-mode-tower-defense"),
        RVSB(Iconc.planeOutline, Accent.BLUE, "player-stats-mode-rvsb"),
        EVENT(Iconc.effect, Accent.ORANGE, "player-stats-mode-other");

        final char icon;
        final Accent accent;
        final String key;

        ModeLook(char icon, Accent accent, String key) {
            this.icon = icon;
            this.accent = accent;
            this.key = key;
        }

        /** Events and any category this build does not know yet share one look. */
        static ModeLook of(String category) {
            for (ModeLook look : values()) {
                if (look.name().equals(category)) return look;
            }
            return EVENT;
        }
    }

    /** A labelled figure in a mode's card. */
    private record Fact(String label, String value) {}

    private static Fact fact(Localization local, String row, String value) {
        return new Fact(t(local, "player-stats-row-" + row), value);
    }

    /** "160 (53%)": a count of wins with its rate. */
    private static String rate(NumberFormat nf, long wins, long percent) {
        return "[lime]" + nf.format(wins) + "[] [gray](" + percent + "%)[]";
    }

    /** Leaves, the best streak and the time played: only the projection records them. */
    private static void participation(List<Fact> facts, ModeStatsSummary mode, boolean detailed, NumberFormat nf,
                                      Localization local) {
        if (!detailed) return;
        facts.add(fact(local, "left", nf.format(mode.left())));
        facts.add(fact(local, "best-streak", nf.format(mode.bestStreak())));
        if (mode.playMs() > 0) facts.add(fact(local, "time", hours(mode.playMs(), nf, local)));
    }

    private static void addFacts(List<VNode> cards, List<Integer> heights, float width, ModeLook mode,
                                 List<Fact> facts, Localization local) {
        cards.add(Kit.card(width, mode.accent, mode.icon + " " + t(local, mode.key), (content, inner) -> {
            for (Fact fact : facts) content.add(factRow(fact, inner)).row();
        }));
        heights.add(2 + facts.size());
    }

    /** The label on the left, the figure against the right edge. */
    private static VNode factRow(Fact fact, float width) {
        float valueWidth = Math.min(width / 2f, TextWidth.of(fact.value()) + GAP);
        return Ui.table(row -> {
            row.add(Kit.text("[gray]" + fact.label() + "[]", width - valueWidth));
            row.add(Kit.right("[white]" + fact.value() + "[]", valueWidth));
        });
    }

    /** Whole hours, or minutes while there is less than an hour. */
    private static String hours(long ms, NumberFormat nf, Localization local) {
        long minutes = ms / 60_000;
        if (minutes < 60) return t(local, "player-menu-time-minutes", args("value", minutes), minutes + "m");
        String value = nf.format(minutes / 60);
        return t(local, "player-menu-time-hours", args("value", value), value + "h");
    }

    /** One column keeps the cards in order; two put each card under the shorter column so far. */
    private static VNode balanced(Screen screen, List<VNode> cards, List<Integer> heights) {
        if (screen.columns() == 1) return Kit.columns(screen, cards);
        List<VNode> left = new ArrayList<>();
        List<VNode> right = new ArrayList<>();
        int leftHeight = 0;
        int rightHeight = 0;
        for (int i = 0; i < cards.size(); i++) {
            if (leftHeight <= rightHeight) {
                left.add(cards.get(i));
                leftHeight += heights.get(i);
            } else {
                right.add(cards.get(i));
                rightHeight += heights.get(i);
            }
        }
        return Kit.columns(screen, left, right);
    }

    /** A section a mode adds to the profile, such as a rating ladder, as a card of its own; in short, its headline and details. */
    static VNode sectionCard(float width, ProfileSection section, boolean withLines) {
        return Kit.card(width, (content, inner) -> {
            StringBuilder text = new StringBuilder(section.headline());
            if (!section.details().isEmpty()) {
                text.append('\n').append(String.join(SEPARATOR, section.details()));
            }
            if (withLines) {
                for (String line : section.lines()) {
                    text.append('\n').append(line);
                }
            }
            content.add(Kit.text(text.toString(), inner)).row();
        });
    }

    /** A ready projection without games: a newcomer, or someone whose games all were excluded. */
    static boolean hasNoGames(PlayerStatsOverview stats) {
        return "ready".equals(stats.status()) && stats.overall().gamesPlayed() == 0;
    }

    /** The mode sections in the viewer's language; a section that fails to render is left out. */
    static List<ProfileSection> renderSections(ProfileModel model, Localization local) {
        List<ProfileSection> sections = new ArrayList<>();
        if (local == null) {
            return sections;
        }
        for (ProfileSectionView view : model.sections()) {
            try {
                sections.add(view.render(local));
            } catch (Exception ignored) {
                // One mode's section must not take the whole profile down.
            }
        }
        return sections;
    }

    static String renderBlockRatioBar(long built, long decon, long destroyed, int totalBars) {
        long sum = built + decon + destroyed;
        if (sum <= 0) {
            return "[darkgray]" + "■".repeat(totalBars) + "[]";
        }
        int builtBars = Math.round((float) built / sum * totalBars);
        int deconBars = Math.round((float) decon / sum * totalBars);
        int destroyedBars = totalBars - builtBars - deconBars;
        if (destroyedBars < 0) {
            if (builtBars > deconBars) builtBars += destroyedBars;
            else deconBars += destroyedBars;
            destroyedBars = 0;
        }
        return "[lime]" + "■".repeat(Math.max(0, builtBars))
                + "[orange]" + "■".repeat(Math.max(0, deconBars))
                + "[scarlet]" + "■".repeat(Math.max(0, destroyedBars)) + "[]";
    }
}
