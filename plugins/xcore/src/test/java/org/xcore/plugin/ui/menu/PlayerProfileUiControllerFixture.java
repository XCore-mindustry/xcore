package org.xcore.plugin.ui.menu;

import com.ospx.flubundle.Bundle;
import com.ospx.flubundle.Localizer;
import mindustry.gen.Player;
import mindustry.net.NetConnection;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.integration.profile.ProfileSection;
import org.xcore.plugin.integration.profile.ProfileSectionView;
import org.xcore.plugin.model.AggregatedPlayerStats;
import org.xcore.plugin.model.ModeStatsSummary;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.PlayerStatsOverview;
import org.xcore.plugin.permission.RolesWorld;
import org.xcore.plugin.player.Badge;
import org.xcore.plugin.service.PlayerDisplayService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Supplier;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Builds a {@link PlayerProfileUiController} for {@code session} looking at its own profile, with
 * mocks for every dependency. A test replaces only the fields it cares about. By default the
 * viewer is online but no one is listed, names sort by nickname, there is no match history and
 * details load into nothing.
 */
public final class PlayerProfileUiControllerFixture {
    public PlayerMenu menu = mock(PlayerMenu.class);
    public AuditHistoryMenu auditHistory = mock(AuditHistoryMenu.class);
    public SessionService sessions = mock(SessionService.class);
    public PlayerDisplayService display = mock(PlayerDisplayService.class);
    public PlayerProfileView view = view();
    public Session session;
    public PlayerData target;

    public PlayerProfileUiControllerFixture(Session session) {
        this.session = session;
        this.target = session.data;
        when(sessions.get(session.data.uuid)).thenReturn(session);
        when(display.resolveBaseName(any(), any())).thenAnswer(i -> Objects.requireNonNullElse(((PlayerData) i.getArgument(0)).nickname, ""));
        when(menu.loadDetails(any(), any())).thenReturn(dialog -> { });
    }

    public static PlayerProfileView view() {
        return new PlayerProfileView(new ProfileOverviewView(), new ProfileStatsView(), new ProfilePlayersView());
    }

    public PlayerProfileUiController build() {
        return new PlayerProfileUiController(menu, auditHistory, sessions, display, view, session, target);
    }

    /** A ladder section with a headline, details and a line of its own. */
    public static final ProfileSectionView SECTION = local -> new ProfileSection(
            "Duel: Titanium 1642", List.of("12 matches", "place 4"), List.of("Season 3 ends in 12d"));

    /** A player online with a profile filled in, whose texts are their keys. */
    @SuppressWarnings("unchecked")
    public static Session session(String uuid, boolean mobile) {
        PlayerData data = new PlayerData(uuid, true);
        data.pid = 42;
        data.nickname = "TestUser";
        data.customNickname = "[#2CABFEFF]EpicBuilder";
        data.description = "Logic master";
        data.admin = false;
        data.activeBadge = Badge.DEVELOPER.id();
        data.badgeSymbolColorMode = "default";
        data.createdModelTime = System.currentTimeMillis() - 86400000L;
        data.totalPlayTime = 120; // 2 hours

        Bundle bundle = mock(Bundle.class);
        Localizer localizer = mock(Localizer.class);
        when(localizer.locale()).thenReturn(Locale.ENGLISH);
        when(localizer.format(anyString())).thenAnswer(i -> i.getArgument(0));
        when(localizer.format(anyString(), anyMap())).thenAnswer(i -> i.getArgument(0));
        when(bundle.localizer(any(Supplier.class))).thenReturn(localizer);

        Player player = Player.create();
        player.con = mock(NetConnection.class);
        player.con.mobile = mobile;

        Session session = new Session(
                new TomlSecretsConfig(),
                bundle,
                null,
                mock(PlayerDataRepository.class),
                player,
                data
        );
        session.permissions = RolesWorld.permissionsFor(session);
        return session;
    }

    /** Figures as the legacy reader gives them. */
    public static PlayerStatsOverview sampleStats() {
        return new PlayerStatsOverview(
                new AggregatedPlayerStats(50, 30, 1000, 200, 100, 50, 10),
                new ModeStatsSummary(20, 14, 0, 0, 0, 0),
                new ModeStatsSummary(15, 0, 50, 25, 0, 0),
                new ModeStatsSummary(15, 10, 1, 8, 1, 8)
        );
    }
}
