package org.xcore.plugin.ui.menu;

import mindustry.gen.Iconc;
import mindustry.ui.builder.UiDslWriter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.integration.profile.ProfileSection;
import org.xcore.plugin.integration.profile.ProfileSectionView;
import org.xcore.plugin.model.AggregatedPlayerStats;
import org.xcore.plugin.model.ModeStatsSummary;
import org.xcore.plugin.model.PlayerStatsOverview;
import org.xcore.plugin.permission.RolesWorld;
import org.xcore.plugin.player.Badge;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.ui.kit.LayoutAssert;
import org.xcore.plugin.ui.kit.Screen;
import org.xcore.plugin.ui.menu.PlayerProfileUiController.OnlinePlayerRow;
import org.xcore.plugin.ui.menu.PlayerProfileUiController.ProfileModel;
import org.xcore.plugin.ui.menu.PlayerProfileUiController.Tab;
import org.xcore.ui.LocalizerResolver;
import org.xcore.ui.VNode;
import org.xcore.ui.VNodeCompiler;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.xcore.plugin.ui.menu.PlayerProfileUiController.PLAYERS_PER_PAGE;
import static org.xcore.plugin.ui.menu.PlayerProfileUiControllerFixture.SECTION;
import static org.xcore.plugin.ui.menu.PlayerProfileUiControllerFixture.sampleStats;
import static org.xcore.plugin.ui.menu.PlayerProfileUiControllerFixture.session;

class PlayerProfileViewTest {
    private static final PlayerProfileView VIEW = PlayerProfileUiControllerFixture.view();

    /** A controller for {@code session} looking at its own profile: what draws the models laid out here. */
    private static PlayerProfileUiController controller(Session session) {
        return new PlayerProfileUiControllerFixture(session).build();
    }

    /** The window as {@code screen} sees it, for a viewer without match history. */
    private static VNode window(ProfileModel model, Screen screen, Session session) {
        return VIEW.window(model, screen, session, false);
    }

    @Test
    @DisplayName("renderBlockRatioBar produces proportional 3-color blocks")
    void renderBlockRatioBar_proportional() {
        String bar = ProfileStatsView.renderBlockRatioBar(100, 0, 0, 10);
        assertThat(bar).contains("[lime]");
        assertThat(bar).contains("■");

        String zeroBar = ProfileStatsView.renderBlockRatioBar(0, 0, 0, 10);
        assertThat(zeroBar).contains("[darkgray]");
    }

    @Test
    @DisplayName("the stats tab gives tower defence and Red vs Blue their own cards")
    void render_towerDefenceAndRvsbCards() {
        Session session = session("uuid-1", true);
        PlayerProfileUiController controller = controller(session);
        var stats = new PlayerStatsOverview(
                new AggregatedPlayerStats(12, 3, 0, 0, 0, 0, 0),
                ModeStatsSummary.EMPTY, ModeStatsSummary.EMPTY, ModeStatsSummary.EMPTY,
                "ready", false, true, 0, 0, List.of(), 0,
                new ModeStatsSummary(8, 0, 37, 14, 0, 0),
                new ModeStatsSummary(4, 3, 0, 0, 0, 0));

        VNode tree = controller.render(controller.createInitialModel(
                Tab.STATS, new ProfileDetails(stats, null, List.of())));

        String dsl = UiDslWriter.write(new VNodeCompiler(LocalizerResolver.IDENTITY).compile(tree));
        assertThat(dsl).contains("player-stats-mode-tower-defense", "player-stats-mode-rvsb", "37")
                .doesNotContain("player-stats-mode-survival", "player-stats-mode-other");
    }

    @Test
    @DisplayName("a mode section that fails to render is left out without breaking the profile")
    void render_skipsBrokenSection() {
        Session session = session("uuid-1", false);
        PlayerProfileUiController controller = controller(session);
        ProfileSectionView broken = local -> {
            throw new IllegalStateException("boom");
        };

        VNode tree = controller.render(controller.createInitialModel(
                Tab.OVERVIEW,
                new ProfileDetails(sampleStats(), null, List.of(broken, SECTION))));

        String dsl = UiDslWriter.write(new VNodeCompiler(LocalizerResolver.IDENTITY).compile(tree));
        assertThat(dsl).contains("Duel: Titanium 1642");
    }

    @Test
    @DisplayName("render compiles valid VNode tree across all tabs without errors")
    void render_compilesAcrossTabs() {
        Session session = session("uuid-1", false);
        PlayerProfileUiController controller = controller(session);
        PlayerStatsOverview stats = sampleStats();

        VNodeCompiler compiler = new VNodeCompiler(LocalizerResolver.IDENTITY);

        // 1. Overview tab
        ProfileModel overviewModel = controller.createInitialModel(
                Tab.OVERVIEW, new ProfileDetails(stats, 1, List.of(SECTION))
        );
        VNode overviewTree = controller.render(overviewModel);
        assertThat(overviewTree).isNotNull();

        var builder = compiler.compile(overviewTree);
        String dsl = UiDslWriter.write(builder);
        assertThat(dsl).contains("table");
        assertThat(dsl).contains("Duel: Titanium 1642", "12 matches", "place 4", "Season 3 ends in 12d");

        // 2. Stats tab
        ProfileModel statsModel = overviewModel.withTab(Tab.STATS);
        VNode statsTree = controller.render(statsModel);
        assertThat(statsTree).isNotNull();
        String statsDsl = UiDslWriter.write(compiler.compile(statsTree));
        assertThat(statsDsl).contains("table");
        assertThat(statsDsl).contains("Duel: Titanium 1642", "12 matches");
        assertThat(statsDsl).doesNotContain("Season 3 ends in 12d");

        // 3. Players tab

        OnlinePlayerRow row = new OnlinePlayerRow(
                "p-2", 100, "test_user", "OnlineUser", null, Badge.DEVELOPER.id(), "default", false, "FFD37F"
        );
        ProfileModel playersModel = overviewModel
                .withTab(Tab.PLAYERS)
                .withPlayers(List.of(row), 1, 1);
        VNode playersTree = controller.render(playersModel);
        assertThat(playersTree).isNotNull();
        String playersDsl = UiDslWriter.write(compiler.compile(playersTree));
        assertThat(playersDsl).contains("table");
        assertThat(playersDsl).contains("action:inspect:p-2");
    }

    @Test
    @DisplayName("overview tab renders bio with native color markup and wrapped layout")
    void overviewTab_rendersColoredBio_withWrapping() {
        Session session = session("uuid-1", false);
        session.data.description = "[#f7b6c]Ri[#f5a9b]T[#f39cac]r [gray] - my [white]Y [red]T [gray] ( [#f7b6c]@Ri[#f5a9b]T[#f39cac]rmm [gray]) [sky] Telegram [gray] - ( [#f7b6c]@Ri[#f5a9b]T[#f39cac]raa [gray])";

        PlayerProfileUiController controller = controller(session);
        ProfileModel model = controller.createInitialModel(
                Tab.OVERVIEW, new ProfileDetails(null, 1, List.of())
        );

        VNode overviewTree = controller.render(model);
        VNodeCompiler compiler = new VNodeCompiler(LocalizerResolver.IDENTITY);
        String dsl = UiDslWriter.write(compiler.compile(overviewTree));

        // Must preserve color codes without escaping brackets to [[
        assertThat(dsl).contains("[#f7b6c]Ri[#f5a9b]T[#f39cac]r");
        assertThat(dsl).doesNotContain("[[#f7b6c]");
        assertThat(dsl).contains("wrap: true");
    }

    /** A profile with everything there is to show: sections of two ladders, figures in the millions, a long bio. */
    private ProfileModel crowdedProfile(PlayerProfileUiController controller, Session session,
                                                                  boolean admin) {
        session.data.description = "Строю схемы на логике, играю с 2021 года. Пишите в Discord, если нужна помощь с процессорами!";
        session.data.admin = admin;
        session.player.admin = admin;
        session.data.username = "a_username_of_the_longest_kind_1";
        ProfileSectionView ladder = local -> new ProfileSection(
                "[accent]\uf7a9[] [white]Mini-PvP:[] [#b4c7dc]Титан III[] [accent]1642[]",
                List.of("[white]112[] [gray]матчей[]", "[lime]61%[] [gray]побед[]", "[gray]место[] [accent]#4[]"),
                List.of("[lightgray]Сезон 3 закончится через [white]12 д 4 ч[][]", "[lightgray]58 ELO до [white]Алмаз I[][]"));
        var recent = new java.util.ArrayList<PlayerStatsOverview.RecentMatch>();
        // Every category, one this build does not know, and a match whose map is unknown.
        List<String> categories = List.of("PVP", "SURVIVAL", "HEXED", "EVENT", "[scarlet]attack-and-defence-long-mode");
        List<String> outcomes = List.of("WIN", "LOSS", "LEFT", "NOT_COUNTED", "WIN");
        for (int i = 0; i < categories.size(); i++) {
            recent.add(new PlayerStatsOverview.RecentMatch(categories.get(i), outcomes.get(i), 1_760_000_000_000L,
                    i == 1 ? null : "[#ff0000]Крепость на краю бесконечной пустыни v12"));
        }
        // Rebuilding, with every materialized figure filled: the most text the profile can show.
        var stats = new PlayerStatsOverview(
                new AggregatedPlayerStats(1250, 730, 1_204_000, 220_000, 180_500, 5020, 4100),
                new ModeStatsSummary(420, 260, 0, 0, 0, 0, 88, 12, 31, 9_000_000_000L, false),
                new ModeStatsSummary(315, 120, 250, 125, 0, 0, 140, 3, 17, 7_000_000_000L, true),
                new ModeStatsSummary(115, 40, 1, 38, 1, 38, 20, 1, 9, 1_000_000_000L, false),
                "ready", true, true, 248, 12, recent, 18_000_000_000L);
        List<OnlinePlayerRow> online = new java.util.ArrayList<>();
        for (int i = 0; i < 20; i++) {
            online.add(new OnlinePlayerRow("p-" + i, 100 + i,
                    i % 2 == 0 ? "a_username_of_the_longest_kind_" + i : "",
                    "A_rather_long_nickname_of_player_" + i, i % 3 == 0 ? "[#2CABFE]Epic[#ff5555]Builder" + i : null,
                    i % 2 == 0 ? Badge.DEVELOPER.id() : "", "default", i % 4 == 0, "FFD37F"));
        }
        return controller.createInitialModel(Tab.OVERVIEW,
                        new ProfileDetails(stats, 3, List.of(ladder, ladder)))
                .withPlayers(online, online.size(), 1);
    }

    @Test
    @DisplayName("every tab is laid out for every screen in every language")
    void window_isLaidOutForEveryScreen() {
        for (String language : LayoutAssert.LANGUAGES) {
            for (boolean admin : new boolean[]{false, true}) {
                Session session = session("uuid-1", false);
                session.localization = LayoutAssert.localization(language);
                session.pushHistory(() -> { });
                var controller = controller(session);
                var model = crowdedProfile(controller, session, admin);

                for (Tab tab : Tab.values()) {
                    var shown = model.withTab(tab).withPlayersPage(2).withFeedbackMessage(tab == Tab.PLAYERS
                            ? "[scarlet]" + session.locale().t("error-player-not-found") + "[]" : "");
                    for (Screen screen : Screen.ALL) {
                        VNode window = window(shown, screen, session);
                        LayoutAssert.assertLaidOut(window, screen);
                        assertThat(LayoutAssert.allText(window)).doesNotContain("player-stats-", "player-menu-", "audit-menu-");
                        assertThat(LayoutAssert.actions(window)).contains(
                                "action:tab:overview", "action:tab:stats", "action:tab:players", "action:back");
                        assertThat(LayoutAssert.actions(window)).doesNotContain("action:close");
                    }
                    LayoutAssert.assertFitsPacket(controller.render(shown), language + " " + tab);
                }
            }
        }
    }

    @Test
    @DisplayName("the statistics tab gives each mode one card, with no loose separators")
    void statsTab_showsEachModeOnce() {
        Session session = session("uuid-1", false);
        session.localization = LayoutAssert.localization("en");
        var controller = controller(session);
        var model = crowdedProfile(controller, session, false).withTab(Tab.STATS);
        String text = LayoutAssert.allText(window(model, Screen.SMALL, session));

        for (String title : List.of(Iconc.modePvp + " PvP", Iconc.defense + " Survival", Iconc.star + " Hexed")) {
            assertThat(text.split(java.util.regex.Pattern.quote(title), -1)).as(title).hasSize(2);
        }
        assertThat(text).contains("Best win streak", "Reached the last wave").doesNotContain(": ·", "In counted matches");
        // All modes together: 5,000 hours, more than the three modes' 4,722 (the rest is events).
        assertThat(text).contains("5,000h");
    }

    @Test
    @DisplayName("a recent match is dated today, yesterday, by day or with the year, and shorter where room is short")
    void matchDate_shortensWithAge() {
        var local = LayoutAssert.localization("en");
        java.time.ZoneId zone = java.time.ZoneId.systemDefault();
        java.util.function.Function<java.time.LocalDateTime, Long> at = time -> time.atZone(zone).toInstant().toEpochMilli();
        long now = at.apply(java.time.LocalDateTime.of(2026, 11, 8, 15, 0));
        long today = at.apply(java.time.LocalDateTime.of(2026, 11, 8, 14, 5));
        long yesterday = at.apply(java.time.LocalDateTime.of(2026, 11, 7, 22, 10));
        long earlier = at.apply(java.time.LocalDateTime.of(2026, 11, 6, 19, 40));
        long lastYear = at.apply(java.time.LocalDateTime.of(2025, 10, 11, 14, 0));

        assertThat(ProfileOverviewView.matchDate(today, now, local, true)).contains("today", "14:05");
        assertThat(ProfileOverviewView.matchDate(today, now, local, false)).isEqualTo("14:05");
        assertThat(ProfileOverviewView.matchDate(yesterday, now, local, true)).contains("yesterday", "22:10");
        assertThat(ProfileOverviewView.matchDate(yesterday, now, local, false)).isEqualTo("07.11");
        assertThat(ProfileOverviewView.matchDate(earlier, now, local, true)).isEqualTo("06.11 19:40");
        assertThat(ProfileOverviewView.matchDate(lastYear, now, local, true)).isEqualTo("11.10.25");
        long newYear = at.apply(java.time.LocalDateTime.of(2027, 1, 1, 10, 0));
        long newYearsEve = at.apply(java.time.LocalDateTime.of(2026, 12, 31, 23, 10));
        assertThat(ProfileOverviewView.matchDate(newYearsEve, newYear, local, true)).contains("yesterday", "23:10");
        assertThat(ProfileOverviewView.matchDate(newYearsEve, newYear, local, false)).isEqualTo("31.12.26");
        assertThat(ProfileOverviewView.matchDate(0, now, local, true)).isEqualTo("-");
    }

    @Test
    @DisplayName("a player without counted games sees a note instead of a 0% win rate")
    void window_newcomerHasNoWinRate() {
        Session session = session("uuid-1", false);
        var controller = controller(session);
        var newcomer = new PlayerStatsOverview(AggregatedPlayerStats.EMPTY, ModeStatsSummary.EMPTY,
                ModeStatsSummary.EMPTY, ModeStatsSummary.EMPTY, "ready", false, true, 0, 0, List.of());
        var model = controller.createInitialModel(Tab.OVERVIEW, new ProfileDetails(newcomer, null, List.of()));
        String noStats = session.locale().t("player-stats-no-stats");

        for (var tab : List.of(Tab.OVERVIEW, Tab.STATS)) {
            String text = LayoutAssert.allText(window(model.withTab(tab), Screen.SMALL, session));
            assertThat(text).contains(noStats).doesNotContain("0%");
        }
    }

    @Test
    @DisplayName("the legacy reader has no left or streak figures, so the profile shows none")
    void window_legacyStatsShowNoParticipation() {
        Session session = session("uuid-1", false);
        var controller = controller(session);
        var model = controller.createInitialModel(Tab.OVERVIEW,
                new ProfileDetails(sampleStats(), null, List.of()));

        for (var tab : List.of(Tab.OVERVIEW, Tab.STATS)) {
            String text = LayoutAssert.allText(window(model.withTab(tab), Screen.SMALL, session));
            assertThat(text).doesNotContain("Left early").doesNotContain("Best streak");
        }
    }

    @Test
    @DisplayName("the legacy reader still shows destroyed blocks and units; the projection, which has no such counters, does not")
    void window_combatFiguresOnlyFromLegacyReader() {
        Session session = session("uuid-1", false);
        var controller = controller(session);
        var overall = new AggregatedPlayerStats(1250, 730, 1_204_000, 220_000, 180_500, 5020, 4100);
        var legacy = new PlayerStatsOverview(overall, ModeStatsSummary.EMPTY, ModeStatsSummary.EMPTY, ModeStatsSummary.EMPTY);
        var materialized = new PlayerStatsOverview(overall, ModeStatsSummary.EMPTY, ModeStatsSummary.EMPTY,
                ModeStatsSummary.EMPTY, "ready", false, true, 0, 0, List.of());
        String destroyed = session.locale().t("player-stats-row-destroyed");
        String unitsLost = session.locale().t("player-stats-row-units-lost");

        var legacyModel = controller.createInitialModel(Tab.STATS, new ProfileDetails(legacy, null, List.of()));
        assertThat(LayoutAssert.allText(window(legacyModel, Screen.SMALL, session)))
                .contains(destroyed, unitsLost);

        var materializedModel = controller.createInitialModel(Tab.STATS,
                new ProfileDetails(materialized, null, List.of()));
        assertThat(LayoutAssert.allText(window(materializedModel, Screen.SMALL, session)))
                .doesNotContain(destroyed, unitsLost);

        // Figures in the millions still fit, in every language.
        for (String language : LayoutAssert.LANGUAGES) {
            session.localization = LayoutAssert.localization(language);
            for (Screen screen : Screen.ALL) LayoutAssert.assertLaidOut(window(legacyModel, screen, session), screen);
        }
    }

    @Test
    @DisplayName("the profile offers what the viewer may do: settings for one's own, audit for an admin")
    void window_offersActionsByRole() {
        Session session = session("uuid-1", false);
        var controller = controller(session);
        var own = controller.createInitialModel(Tab.OVERVIEW, new ProfileDetails(sampleStats(), 1, List.of()));

        assertThat(LayoutAssert.actions(window(own, Screen.SMALL, session)))
                .contains("action:settings")
                .doesNotContain("action:audit_history", "action:audit_actions", "action:back", "action:back_to_players");

        RolesWorld.asAdmin(session, Instant.now());
        session.player.admin = true;
        var asAdmin = controller.createInitialModel(Tab.STATS, new ProfileDetails(sampleStats(), 1, List.of()));
        assertThat(LayoutAssert.actions(window(asAdmin, Screen.WIDE, session)))
                .contains("action:settings", "action:audit_history", "action:audit_actions");

        // The list of players has none of them: there is no profile on screen to act on.
        assertThat(LayoutAssert.actions(window(asAdmin.withTab(Tab.PLAYERS), Screen.WIDE, session)))
                .doesNotContain("action:settings", "action:audit_history");
    }

    @Test
    @DisplayName("the players tab shows a page of players as rows that open their profiles, with a pager")
    void window_listsOnlinePlayers() {
        Session session = session("uuid-1", false);
        var controller = controller(session);
        var model = crowdedProfile(controller, session, false).withTab(Tab.PLAYERS);

        List<String> first = LayoutAssert.actions(window(model, Screen.NARROW, session));
        assertThat(first.stream().filter(a -> a.startsWith("action:inspect:")))
                .hasSize(PLAYERS_PER_PAGE).contains("action:inspect:p-0");
        assertThat(first).contains("action:filter_cycle", "action:refresh_players", "action:page:2").doesNotContain("action:page:0");

        List<String> last = LayoutAssert.actions(window(model.withPlayersPage(3), Screen.NARROW, session));
        assertThat(last.stream().filter(a -> a.startsWith("action:inspect:"))).hasSize(20 - 2 * PLAYERS_PER_PAGE);
        assertThat(last).contains("action:page:2").doesNotContain("action:page:4");
    }
}
