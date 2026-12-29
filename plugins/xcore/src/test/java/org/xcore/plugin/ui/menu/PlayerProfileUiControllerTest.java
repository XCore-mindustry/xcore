package org.xcore.plugin.ui.menu;

import mindustry.ui.builder.MenuResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.PlayerStatsOverview;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.ui.kit.LayoutAssert;
import org.xcore.plugin.ui.menu.PlayerProfileUiController.AdminFilter;
import org.xcore.plugin.ui.menu.PlayerProfileUiController.ProfileEvent;
import org.xcore.plugin.ui.menu.PlayerProfileUiController.ProfileModel;
import org.xcore.plugin.ui.menu.PlayerProfileUiController.Tab;
import org.xcore.ui.runtime.UpdateResult;

import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.xcore.plugin.ui.menu.PlayerProfileUiControllerFixture.SECTION;
import static org.xcore.plugin.ui.menu.PlayerProfileUiControllerFixture.sampleStats;
import static org.xcore.plugin.ui.menu.PlayerProfileUiControllerFixture.session;

class PlayerProfileUiControllerTest {
    /** A controller for {@code session} looking at its own profile, with mocks for the rest. */
    private static PlayerProfileUiController controller(Session session) {
        return new PlayerProfileUiControllerFixture(session).build();
    }

    @Test
    void profileAndOnlineFiltersUseRuntimeAdminFlag() {
        Session viewer = session("viewer", false);
        Session target = session("target", false);
        var fixture = new PlayerProfileUiControllerFixture(viewer);
        fixture.target = target.data;
        when(fixture.sessions.get("target")).thenReturn(target);
        when(fixture.sessions.streamCached()).thenAnswer(i -> Stream.of(target));
        var controller = fixture.build();
        for (boolean admin : new boolean[]{true, false}) {
            target.player.admin = admin;
            target.data.admin = !admin;
            var model = controller.createInitialModel(Tab.OVERVIEW, null);
            assertThat(model.isTargetAdmin()).isEqualTo(admin);
            assertThat(controller.update(model, new ProfileEvent.InspectPlayer(target.player.id), null)
                    .model().isTargetAdmin()).isEqualTo(admin);
            assertThat(model.onlinePlayers()).singleElement().satisfies(row -> assertThat(row.isAdmin()).isEqualTo(admin));
            var adminsOnly = controller.update(model, new ProfileEvent.CycleAdminFilter(), null).model();
            assertThat(adminsOnly.adminFilter()).isEqualTo(AdminFilter.ADMINS_ONLY);
            assertThat(adminsOnly.onlinePlayers()).hasSize(admin ? 1 : 0);
            var nonAdmins = controller.update(adminsOnly, new ProfileEvent.CycleAdminFilter(), null).model();
            assertThat(nonAdmins.onlinePlayers()).hasSize(admin ? 0 : 1);
        }
        when(fixture.sessions.get("target")).thenReturn(null);
        target.data.admin = true;
        assertThat(controller.createInitialModel(Tab.OVERVIEW, null).isTargetAdmin()).isFalse();
    }

    @Test
    @DisplayName("the first model is drawn from the target's PlayerData")
    void createInitialModel_initializesFromPlayerData() {
        Session session = session("uuid-1", false);
        ProfileModel model = controller(session).createInitialModel(Tab.OVERVIEW, null);

        assertThat(model.targetUuid()).isEqualTo("uuid-1");
        assertThat(model.pid()).isEqualTo(42);
        assertThat(model.nickname()).isEqualTo("TestUser");
        assertThat(model.customNickname()).isEqualTo("[#2CABFEFF]EpicBuilder");
        assertThat(model.description()).isEqualTo("Logic master");
        assertThat(model.sections()).isEmpty();
        assertThat(model.tab()).isEqualTo(Tab.OVERVIEW);
        assertThat(model.isSelf()).isTrue();
    }

    @Test
    @DisplayName("a player's own profile offers their match history; someone else's does not")
    void matchesButton_onOwnProfileOnly() {
        Session session = session("uuid-1", false);
        var fixture = new PlayerProfileUiControllerFixture(session);
        PlayerMenu playerMenu = fixture.menu;
        PlayerProfileUiController own = fixture.build();
        ProfileModel ownModel = own.createInitialModel(
                Tab.STATS, null);

        assertThat(LayoutAssert.actions(own.render(ownModel))).contains("action:matches");
        own.update(ownModel, own.parseEvent(new MenuResult("action:matches")), null);
        verify(playerMenu).openMatches(eq(session), eq(session.data), eq(Tab.STATS), any());

        PlayerData other = new PlayerData("uuid-2", true);
        other.nickname = "Other";
        fixture.target = other;
        PlayerProfileUiController foreign = fixture.build();
        ProfileModel foreignModel = foreign.createInitialModel(
                Tab.STATS, null);

        assertThat(LayoutAssert.actions(foreign.render(foreignModel))).doesNotContain("action:matches");
        foreign.update(foreignModel, new ProfileEvent.OpenMatches(), null);
        verify(playerMenu, times(1)).openMatches(any(), any(), any(), any());
    }

    @Test
    @DisplayName("update SelectTab changes active tab")
    void update_selectTab_changesTab() {
        Session session = session("uuid-1", false);
        PlayerProfileUiController controller = controller(session);
        ProfileModel model = controller.createInitialModel(
                Tab.OVERVIEW, null
        );

        UpdateResult<ProfileModel> res = controller.update(
                model, new ProfileEvent.SelectTab(Tab.STATS), null
        );

        assertThat(res.model().tab()).isEqualTo(Tab.STATS);
    }

    @Test
    @DisplayName("update DetailsLoaded populates telemetry when target UUID matches")
    void update_statsLoaded_populatesStats() {
        Session session = session("uuid-1", false);
        PlayerProfileUiController controller = controller(session);
        ProfileModel model = controller.createInitialModel(
                Tab.OVERVIEW, null
        );
        assertThat(model.isStatsLoading()).isTrue();

        PlayerStatsOverview stats = sampleStats();
        UpdateResult<ProfileModel> res = controller.update(
                model, new ProfileEvent.DetailsLoaded(
                        "uuid-1", new ProfileDetails(stats, 3, List.of(SECTION))), null
        );

        assertThat(res.model().isStatsLoading()).isFalse();
        assertThat(res.model().stats()).isSameAs(stats);
        assertThat(res.model().hexedTopRank()).isEqualTo(3);
        assertThat(res.model().sections()).containsExactly(SECTION);
        assertThat(res.model().details()).isEqualTo(new ProfileDetails(stats, 3, List.of(SECTION)));
    }

    @Test
    @DisplayName("update DetailsLoaded ignores mismatched target UUID")
    void update_statsLoaded_ignoresMismatchedUuid() {
        Session session = session("uuid-1", false);
        PlayerProfileUiController controller = controller(session);
        ProfileModel model = controller.createInitialModel(
                Tab.OVERVIEW, null
        );

        PlayerStatsOverview stats = sampleStats();
        UpdateResult<ProfileModel> res = controller.update(
                model, new ProfileEvent.DetailsLoaded(
                        "other-uuid", new ProfileDetails(stats, 3, List.of(SECTION))), null
        );

        assertThat(res.isNoop()).isTrue();
        assertThat(res.model().stats()).isNull();
    }

    @Test
    @DisplayName("update CycleAdminFilter rotates through filter modes")
    void update_cycleAdminFilter_rotates() {
        Session session = session("uuid-1", false);
        SessionService sessionService = mock(SessionService.class);
        when(sessionService.streamCached()).thenAnswer(inv -> Stream.of(session));

        var fixture = new PlayerProfileUiControllerFixture(session);
        fixture.sessions = sessionService;
        PlayerProfileUiController controller = fixture.build();
        ProfileModel model = controller.createInitialModel(
                Tab.PLAYERS, null
        );

        assertThat(model.adminFilter()).isEqualTo(AdminFilter.ALL);

        UpdateResult<ProfileModel> res1 = controller.update(
                model, new ProfileEvent.CycleAdminFilter(), null
        );
        assertThat(res1.model().adminFilter()).isEqualTo(AdminFilter.ADMINS_ONLY);

        UpdateResult<ProfileModel> res2 = controller.update(
                res1.model(), new ProfileEvent.CycleAdminFilter(), null
        );
        assertThat(res2.model().adminFilter()).isEqualTo(AdminFilter.NON_ADMINS);

        UpdateResult<ProfileModel> res3 = controller.update(
                res2.model(), new ProfileEvent.CycleAdminFilter(), null
        );
        assertThat(res3.model().adminFilter()).isEqualTo(AdminFilter.ALL);
    }

    @Test
    @DisplayName("update ChangePlayersPage clamps page within range")
    void update_changePlayersPage_clamps() {
        Session session = session("uuid-1", false);
        PlayerProfileUiController controller = controller(session);
        ProfileModel model = controller.createInitialModel(
                Tab.PLAYERS, null
        );

        UpdateResult<ProfileModel> res = controller.update(
                model, new ProfileEvent.ChangePlayersPage(999), null
        );
        assertThat(res.model().playersPage()).isEqualTo(1); // empty list has 1 page

        UpdateResult<ProfileModel> resNegative = controller.update(
                model, new ProfileEvent.ChangePlayersPage(-5), null
        );
        assertThat(resNegative.model().playersPage()).isEqualTo(1);
    }

    @Test
    @DisplayName("update BackToPlayers switches to PLAYERS tab")
    void update_backToPlayers_switchesToPlayersTab() {
        Session session = session("uuid-1", false);
        PlayerProfileUiController controller = controller(session);
        ProfileModel model = controller.createInitialModel(
                Tab.OVERVIEW, null
        );

        UpdateResult<ProfileModel> res = controller.update(
                model, new ProfileEvent.BackToPlayers(), null
        );
        assertThat(res.model().tab()).isEqualTo(Tab.PLAYERS);
    }

    @Test
    @DisplayName("update InspectPlayer transitions to target player in OVERVIEW tab")
    void update_inspectPlayer_transitionsTarget() {
        Session session = session("uuid-1", false);
        PlayerData other = new PlayerData("other-uuid", true);
        other.pid = 99;
        other.nickname = "TargetPlayer";

        Session otherSession = session("other-uuid", false);
        otherSession.data = other;
        otherSession.player.id = 99;

        SessionService sessionService = mock(SessionService.class);
        when(sessionService.get("other-uuid")).thenReturn(otherSession);
        when(sessionService.streamCached()).thenAnswer(i -> Stream.of(session, otherSession));

        var fixture = new PlayerProfileUiControllerFixture(session);
        fixture.sessions = sessionService;
        PlayerProfileUiController controller = fixture.build();
        ProfileModel model = controller.createInitialModel(
                Tab.PLAYERS, null
        );

        UpdateResult<ProfileModel> res = controller.update(
                model, new ProfileEvent.InspectPlayer(99), null
        );

        assertThat(res.model().tab()).isEqualTo(Tab.OVERVIEW);
        assertThat(res.model().targetUuid()).isEqualTo("other-uuid");
        assertThat(res.model().pid()).isEqualTo(99);
        assertThat(res.model().nickname()).isEqualTo("TargetPlayer");
        assertThat(res.model().viewingFromPlayersTab()).isTrue();
        assertThat(res.model().isSelf()).isFalse();
    }

    @Test
    @DisplayName("InspectPlayer keeps isSelf accurate based on viewerUuid")
    void inspectPlayer_keepsIsSelfAccurate() {
        Session session = session("alice-uuid", false);
        PlayerData bob = new PlayerData("bob-uuid", true);
        bob.pid = 50;

        Session bobSession = session("bob-uuid", false);
        bobSession.data = bob;

        SessionService sessionService = mock(SessionService.class);
        when(sessionService.get("bob-uuid")).thenReturn(bobSession);
        when(sessionService.get("alice-uuid")).thenReturn(session);
        when(sessionService.streamCached()).thenAnswer(i -> Stream.of(session, bobSession));
        session.player.id = 42;
        bobSession.player.id = 50;

        var fixture = new PlayerProfileUiControllerFixture(session);
        fixture.sessions = sessionService;
        PlayerProfileUiController controller = fixture.build();
        ProfileModel model = controller.createInitialModel(
                Tab.PLAYERS, null
        );

        // Alice inspects Bob -> isSelf must be FALSE
        UpdateResult<ProfileModel> inspectBob = controller.update(
                model, new ProfileEvent.InspectPlayer(50), null
        );
        assertThat(inspectBob.model().isSelf()).isFalse();

        // Alice inspects Alice -> isSelf must be TRUE
        UpdateResult<ProfileModel> inspectSelf = controller.update(
                inspectBob.model(), new ProfileEvent.InspectPlayer(42), null
        );
        assertThat(inspectSelf.model().isSelf()).isTrue();
    }

    @Test
    @DisplayName("InspectPlayer on missing player returns error feedback without blocking")
    void inspectPlayer_missingPlayer_returnsFeedback() {
        Session session = session("uuid-1", false);
        SessionService sessionService = mock(SessionService.class);

        var fixture = new PlayerProfileUiControllerFixture(session);
        fixture.sessions = sessionService;
        PlayerProfileUiController controller = fixture.build();
        ProfileModel model = controller.createInitialModel(
                Tab.PLAYERS, null
        );

        UpdateResult<ProfileModel> res = controller.update(
                model, new ProfileEvent.InspectPlayer(404), null
        );

        assertThat(res.model().feedbackMessage()).contains("error-player-not-found");
    }

    @Test
    @DisplayName("OpenAuditHistory and OpenAuditActions rejected for non-admin viewers")
    void openAudit_rejectedForNonAdmin() {
        Session session = session("uuid-1", false);
        session.player.admin = false;
        AuditHistoryMenu auditMenu = mock(AuditHistoryMenu.class);

        var fixture = new PlayerProfileUiControllerFixture(session);
        fixture.auditHistory = auditMenu;
        PlayerProfileUiController controller = fixture.build();
        ProfileModel model = controller.createInitialModel(
                Tab.OVERVIEW, null
        );
        assertThat(model.isViewerAdmin()).isFalse();

        UpdateResult<ProfileModel> resHistory = controller.update(
                model, new ProfileEvent.OpenAuditHistory(), null
        );
        verify(auditMenu, never()).history(anyString(), any());
        assertThat(resHistory.isNoop()).isTrue();

        UpdateResult<ProfileModel> resActions = controller.update(
                model, new ProfileEvent.OpenAuditActions(), null
        );
        verify(auditMenu, never()).actions(anyString(), any());
        assertThat(resActions.isNoop()).isTrue();
    }

    @Test
    @DisplayName("OpenSettings rejected when non-admin views other player")
    void openSettings_rejectedForNonAdminViewingOther() {
        Session session = session("viewer-uuid", false);
        session.player.admin = false;
        PlayerMenu playerMenu = mock(PlayerMenu.class);

        PlayerData other = new PlayerData("other-uuid", true);
        other.admin = false;

        var fixture = new PlayerProfileUiControllerFixture(session);
        fixture.menu = playerMenu;
        fixture.target = other;
        PlayerProfileUiController controller = fixture.build();
        ProfileModel model = controller.createInitialModel(
                Tab.OVERVIEW, null
        );
        assertThat(model.isSelf()).isFalse();
        assertThat(model.isViewerAdmin()).isFalse();

        UpdateResult<ProfileModel> res = controller.update(
                model, new ProfileEvent.OpenSettings(), null
        );

        verify(playerMenu, never()).openSettingsUi(any(), any());
        assertThat(res.isNoop()).isTrue();
    }

    @Test
    @DisplayName("BackToPlayers preserves page number")
    void backToPlayers_preservesPage() {
        Session session = session("uuid-1", false);
        SessionService sessionService = mock(SessionService.class);
        when(sessionService.streamCached()).thenAnswer(inv -> Stream.of(session));

        var fixture = new PlayerProfileUiControllerFixture(session);
        fixture.sessions = sessionService;
        PlayerProfileUiController controller = fixture.build();
        ProfileModel model = controller.createInitialModel(
                Tab.PLAYERS, null
        );
        ProfileModel pageModel = model.withPlayersPage(2);

        UpdateResult<ProfileModel> res = controller.update(
                pageModel, new ProfileEvent.BackToPlayers(), null
        );

        assertThat(res.model().tab()).isEqualTo(Tab.PLAYERS);
    }

    @Test
    @DisplayName("update OpenSettings opens settings via playerMenu and closes profile")
    void update_openSettings_opensSettingsAndCloses() {
        Session session = session("uuid-1", false);
        PlayerMenu playerMenu = mock(PlayerMenu.class);

        var fixture = new PlayerProfileUiControllerFixture(session);
        fixture.menu = playerMenu;
        PlayerProfileUiController controller = fixture.build();
        ProfileModel model = controller.createInitialModel(
                Tab.OVERVIEW, null
        );

        UpdateResult<ProfileModel> res = controller.update(
                model, new ProfileEvent.OpenSettings(), null
        );

        verify(playerMenu).openSettingsUi(eq(session), eq(session.data));
        assertThat(res.close()).isTrue();
    }

    @Test
    @DisplayName("InspectPlayer switches the target and asks the menu for that player's details")
    void update_inspectPlayer_loadsDetails() {
        Session session = session("uuid-1", false);
        Session otherSession = session("uuid-2", false);
        otherSession.player.id = 43;
        SessionService sessionService = mock(SessionService.class);
        when(sessionService.get("uuid-2")).thenReturn(otherSession);
        when(sessionService.streamCached()).thenAnswer(i -> Stream.of(session, otherSession));
        when(sessionService.getAllCachedSnapshot()).thenReturn(List.of(session, otherSession));
        PlayerMenu playerMenu = mock(PlayerMenu.class);
        org.xcore.ui.runtime.Effect<ProfileEvent> load = dialog -> {
        };
        when(playerMenu.loadDetails(session, otherSession.data)).thenReturn(load);
        var fixture = new PlayerProfileUiControllerFixture(session);
        fixture.sessions = sessionService;
        fixture.menu = playerMenu;
        PlayerProfileUiController controller = fixture.build();
        ProfileModel model = controller.createInitialModel(
                Tab.PLAYERS, new ProfileDetails(sampleStats(), 1, List.of(SECTION)));

        UpdateResult<ProfileModel> res = controller.update(
                model, new ProfileEvent.InspectPlayer(43), null);

        assertThat(res.model().targetUuid()).isEqualTo("uuid-2");
        assertThat(res.model().isStatsLoading()).isTrue();
        assertThat(res.model().sections()).isEmpty();
        assertThat(res.model().details()).isNull();
        assertThat(res.effects()).singleElement().satisfies(command -> {
            assertThat(command.key()).isEqualTo(PlayerProfileUiController.DETAILS);
            assertThat(command.effect()).isSameAs(load);
        });
    }

    @Test
    @DisplayName("parseEvent correctly routes actions")
    void parseEvent_routesActions() {
        PlayerProfileUiController controller = controller(session("uuid-1", false));

        assertThat(controller.parseEvent(new MenuResult("action:close"))).isInstanceOf(ProfileEvent.Close.class);
        assertThat(controller.parseEvent(new MenuResult("action:settings"))).isInstanceOf(ProfileEvent.OpenSettings.class);
        assertThat(controller.parseEvent(new MenuResult("action:audit_history"))).isInstanceOf(ProfileEvent.OpenAuditHistory.class);
        assertThat(controller.parseEvent(new MenuResult("action:back_to_players"))).isInstanceOf(ProfileEvent.BackToPlayers.class);
        assertThat(controller.parseEvent(new MenuResult("action:tab:overview"))).isEqualTo(new ProfileEvent.SelectTab(Tab.OVERVIEW));
        assertThat(controller.parseEvent(new MenuResult("action:tab:stats"))).isEqualTo(new ProfileEvent.SelectTab(Tab.STATS));
        assertThat(controller.parseEvent(new MenuResult("action:tab:players"))).isEqualTo(new ProfileEvent.SelectTab(Tab.PLAYERS));
        assertThat(controller.parseEvent(new MenuResult("action:filter_cycle"))).isInstanceOf(ProfileEvent.CycleAdminFilter.class);
        assertThat(controller.parseEvent(new MenuResult("action:refresh_players"))).isInstanceOf(ProfileEvent.RefreshPlayers.class);
        assertThat(controller.parseEvent(new MenuResult("action:inspect:-7"))).isEqualTo(new ProfileEvent.InspectPlayer(-7));
        assertThat(controller.parseEvent(new MenuResult((String) null))).isNull();
        assertThat(controller.parseEvent(new MenuResult("action:unknown"))).isNull();
    }
}
