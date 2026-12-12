package org.xcore.plugin.ui.menu;

import com.ospx.flubundle.Bundle;
import io.avaje.inject.PostConstruct;
import jakarta.inject.Inject;
import jakarta.inject.Provider;
import jakarta.inject.Singleton;
import org.xcore.plugin.permission.TargetHierarchy;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.database.repository.GameDataRepository;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.integration.profile.ProfileSectionRegistry;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.PlayerStatsOverview;
import org.xcore.plugin.model.enums.TopCategory;
import org.xcore.plugin.permission.PermissionNodes;
import org.xcore.plugin.service.PlayerDisplayService;
import org.xcore.plugin.service.PlayerProfileSettingsService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.ui.MenuService;
import org.xcore.plugin.ui.route.MenuRoute;
import org.xcore.ui.runtime.Effect;

@Singleton
public class PlayerMenu extends Menu {

    private final TargetHierarchy hierarchy;
    private final Bundle bundle;
    private final PlayerProfileSettingsService profileSettings;
    private final PlayerDisplayService playerDisplayService;
    private final MenuService menuService;
    private final GameDataRepository gameDataRepository;
    private final PlayerDataRepository playerDataRepository;
    private final Async async;
    private final AuditHistoryMenu auditHistoryMenu;
    private final ProfileSectionRegistry profileSections;
    private final Provider<MatchHistoryMenu> matchHistory;
    private final PlayerProfileView profileView;

    @Inject
    public PlayerMenu(TomlSecretsConfig secretsConfig,
                      SessionService sessionService,
                      GameDataRepository gameDataRepository,
                      PlayerDataRepository playerDataRepository,
                      Bundle bundle,
                      PlayerDisplayService playerDisplayService,
                      PlayerProfileSettingsService profileSettings,
                      AuditHistoryMenu auditHistoryMenu,
                      MenuService menuService,
                      Async async,
                      ProfileSectionRegistry profileSections,
                      TargetHierarchy hierarchy,
                      Provider<MatchHistoryMenu> matchHistory,
                      PlayerProfileView profileView) {
        super(secretsConfig, sessionService);
        this.profileView = profileView;
        this.matchHistory = matchHistory;
        this.hierarchy = hierarchy;
        this.profileSections = profileSections;
        this.bundle = bundle;
        this.profileSettings = profileSettings;
        this.playerDisplayService = playerDisplayService;
        this.menuService = menuService;
        this.gameDataRepository = gameDataRepository;
        this.playerDataRepository = playerDataRepository;
        this.async = async;
        this.auditHistoryMenu = auditHistoryMenu;
    }

    @PostConstruct
    public void init() {
    }

    public void player(String uuid, PlayerData targetData) {
        Session session = sessionService.get(uuid);
        if (session == null || session.data == null) return;
        session.clear();

        if (targetData == null) {
            session.locale().send("error-player-not-found");
            return;
        }

        openProfileUi(session, targetData, PlayerProfileUiController.Tab.OVERVIEW);
    }

    public void openProfileUi(Session session, PlayerData targetData) {
        openProfileUi(session, targetData, PlayerProfileUiController.Tab.OVERVIEW, null);
    }

    public void openProfileUi(Session session, PlayerData targetData, PlayerProfileUiController.Tab tab) {
        openProfileUi(session, targetData, tab, null);
    }

    /** @param preloaded what is already known about the target; {@code null} to read it after opening */
    public void openProfileUi(Session session, PlayerData targetData, PlayerProfileUiController.Tab tab,
                             ProfileDetails preloaded) {
        if (session == null || session.player == null) return;
        session.clear();

        if (targetData == null) {
            if (session.locale() != null) {
                session.locale().send("error-player-not-found");
            }
            return;
        }

        var controller = new PlayerProfileUiController(
                this, auditHistoryMenu, sessionService, playerDisplayService, profileView, session, targetData
        );

        var initialModel = controller.createInitialModel(tab, preloaded);
        var dialog = menuService.openUi(session, controller, initialModel, true);

        if (preloaded == null && dialog != null) {
            dialog.run(PlayerProfileUiController.DETAILS, loadDetails(session, targetData));
        }
    }

    /**
     * Reads the storage-backed part of {@code target}'s profile off the game thread and hands
     * it to the profile dialog that asked for it, while that dialog is still open and has asked
     * for nothing newer.
     */
    public Effect<PlayerProfileUiController.ProfileEvent> loadDetails(Session session, PlayerData target) {
        return dialog -> {
            if (session == null || session.player == null || target == null) return;
            async.forPlayer(session.player, () -> details(target), (player, details) ->
                    dialog.dispatch(new PlayerProfileUiController.ProfileEvent.DetailsLoaded(target.uuid, details)));
        };
    }

    /** Reads who holds {@code username} off the game thread and hands the answer to the settings dialog saving it. */
    Effect<PlayerSettingsUiController.SettingsEvent> checkUsername(String username, PlayerSettingsUiController.SettingsModel saving) {
        return dialog -> async.onMain(playerDataRepository.findByUsernameAsync(username), (holder, error) -> {
            if (error != null) {
                arc.util.Log.err("Username lookup of '" + username + "' failed", error);
            }
            dialog.dispatch(new PlayerSettingsUiController.SettingsEvent.UsernameChecked(
                    saving, error != null, holder == null ? null : holder.uuid));
        });
    }

    /** Blocking. */
    private ProfileDetails details(PlayerData target) {
        Integer hexedTop = playerDataRepository.findTopRank(TopCategory.HEXED, target);
        PlayerStatsOverview stats = gameDataRepository.aggregatePlayerStatsOverview(target.uuid);
        return new ProfileDetails(stats, hexedTop, profileSections.load(target));
    }

    /** Whether the profile can offer the viewer's own match history. */
    public boolean hasMatchHistory() {
        return matchHistory.get() != null;
    }

    /**
     * Opens the viewer's own match history from their profile; its back button returns to the
     * profile as it was.
     */
    public void openMatches(Session session, PlayerData self, PlayerProfileUiController.Tab returnTab,
                            ProfileDetails cached) {
        MatchHistoryMenu menu = matchHistory.get();
        if (menu == null || session == null || session.data == null || !session.data.uuid.equals(self.uuid)) return;
        menu.open(session, null, () -> openProfileUi(session, self, returnTab, cached));
    }

    public void players(String uuid, int page) {
        Session session = sessionService.get(uuid);
        if (session == null || session.data == null) return;
        session.clear();
        openProfileUi(session, session.data, PlayerProfileUiController.Tab.PLAYERS);
    }

    public void settings(String uuid, PlayerData targetData) {
        openSettingsTab(uuid, targetData, PlayerSettingsUiController.Tab.PROFILE);
    }

    public void openSettingsUi(Session session, PlayerData targetData) {
        openSettingsUi(session, targetData, PlayerSettingsUiController.Tab.PROFILE);
    }

    public void openSettingsUi(Session session, PlayerData targetData, PlayerSettingsUiController.Tab tab) {
        if (session == null || session.player == null) return;
        session.clear();
        if (!canAccessSettings(session, targetData)) return;

        // Somebody else's settings are theirs to change only for a viewer who outranks them.
        hierarchy.whenAllowed(session, targetData.uuid, () -> {
            var controller = new PlayerSettingsUiController(this, profileSettings, session, targetData);
            boolean self = session.data != null && targetData.uuid.equals(session.data.uuid);
            Session targetSession = self ? session : sessionService.get(targetData.uuid);
            var initialModel = PlayerSettingsUiController.createModel(session, targetData, tab,
                    targetSession != null ? targetSession.player : null);
            // Filling the screen is what lets the cards scroll on a screen shorter than the settings.
            menuService.openUi(session, controller, initialModel, true);
        }, () -> session.locale().send(TargetHierarchy.DENIED_KEY));
    }

    public void chatSettings(String uuid, PlayerData targetData) {
        openSettingsTab(uuid, targetData, PlayerSettingsUiController.Tab.CHAT);
    }

    public void languageSelectionMenu(String uuid, PlayerData targetData, boolean isTranslator) {
        openSettingsTab(uuid, targetData,
                isTranslator ? PlayerSettingsUiController.Tab.CHAT : PlayerSettingsUiController.Tab.LANGUAGE);
    }

    public void badges(String uuid, PlayerData targetData) {
        openSettingsTab(uuid, targetData, PlayerSettingsUiController.Tab.BADGES);
    }

    public void badgeSymbolColorMode(String uuid, PlayerData targetData) {
        openSettingsTab(uuid, targetData, PlayerSettingsUiController.Tab.BADGES);
    }

    public void allBadges(String uuid, PlayerData targetData) {
        openSettingsTab(uuid, targetData, PlayerSettingsUiController.Tab.BADGES);
    }

    private void openSettingsTab(String uuid, PlayerData targetData, PlayerSettingsUiController.Tab tab) {
        Session session = sessionService.get(uuid);
        if (session == null || session.data == null) return;
        session.clear();
        if (!canAccessSettings(session, targetData)) return;

        openSettingsUi(session, targetData, tab);
    }

    private boolean canAccessSettings(Session session, PlayerData targetData) {
        if (targetData == null) {
            session.locale().send("error-player-not-found");
            return false;
        }
        if (!session.data.uuid.equals(targetData.uuid) && !session.has(PermissionNodes.PLAYERS_SETTINGS_OTHERS)) {
            session.locale().send("error-no-access");
            return false;
        }
        return true;
    }
}
