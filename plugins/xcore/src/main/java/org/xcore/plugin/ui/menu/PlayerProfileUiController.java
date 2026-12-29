package org.xcore.plugin.ui.menu;

import lombok.RequiredArgsConstructor;
import lombok.With;
import mindustry.gen.Iconc;
import mindustry.ui.builder.MenuResult;
import org.xcore.plugin.integration.profile.ProfileSectionView;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.PlayerStatsOverview;
import org.xcore.plugin.permission.PermissionNodes;
import org.xcore.plugin.service.PlayerDisplayService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.ui.VNode;
import org.xcore.ui.kit.Screen;
import org.xcore.ui.runtime.ActionRouter;
import org.xcore.ui.runtime.ControllerContext;
import org.xcore.ui.runtime.UiController;
import org.xcore.ui.runtime.UpdateResult;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import static org.xcore.plugin.ui.kit.Texts.t;

/**
 * A player's profile ({@code /stats}) and the list of who is online ({@code /players}) as tabs of
 * one dialog: who the player is, what the modes say about them, their figures, and the players
 * on the server as rows that open their profiles. {@link PlayerProfileView} lays it out.
 */
@RequiredArgsConstructor
public class PlayerProfileUiController implements UiController<PlayerProfileUiController.ProfileModel, PlayerProfileUiController.ProfileEvent> {

    public static final int PLAYERS_PER_PAGE = 8;

    /** The key of the details load: inspecting another player supersedes the load of the one before. */
    public static final String DETAILS = "details";

    public enum Tab {
        OVERVIEW,
        STATS,
        PLAYERS
    }

    public enum AdminFilter {
        ALL,
        ADMINS_ONLY,
        NON_ADMINS;

        public AdminFilter next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    public record OnlinePlayerRow(
            String uuid,
            int entityId,
            int pid,
            String username,
            String nickname,
            String customNickname,
            String activeBadge,
            String badgeSymbolColorMode,
            boolean isAdmin,
            String playerColorHex
    ) {}

    public record ProfileModel(
            // Viewer identity
            String viewerUuid,

            // Target Player Identity
            String targetUuid,
            int pid,
            String username,
            String nickname,
            String customNickname,
            String description,
            boolean isTargetAdmin,
            boolean isTargetOnline,
            long createdModelTime,
            int totalPlayTime,
            String activeBadge,
            String badgeSymbolColorMode,
            String playerColorHex,

            // What is read from storage, see ProfileDetails
            List<ProfileSectionView> sections,
            Integer hexedTopRank,
            PlayerStatsOverview stats,
            boolean isStatsLoading,

            // Viewer & Context
            boolean isSelf,
            boolean isViewerAdmin,
            @With Tab tab,
            boolean viewingFromPlayersTab,

            // Players Tab State
            @With AdminFilter adminFilter,
            @With int playersPage,
            @With int totalOnlineCount,
            @With List<OnlinePlayerRow> onlinePlayers,
            @With String feedbackMessage
    ) {
        /**
         * The profile of {@code target} on its first tab, for a viewer and a list of players taken
         * from what is on screen.
         *
         * @param details what is already loaded about {@code target}, {@code null} while it is being read
         */
        static ProfileModel of(String viewerUuid, boolean isViewerAdmin, PlayerData target, boolean isOnline,
                               boolean isAdmin, String colorHex, ProfileDetails details, boolean fromPlayersTab,
                               AdminFilter filter, int page, int totalCount, List<OnlinePlayerRow> players) {
            Objects.requireNonNull(target, "target");
            return new ProfileModel(
                    viewerUuid,
                    target.uuid,
                    target.pid,
                    target.username != null ? target.username : "",
                    target.nickname != null ? target.nickname : "",
                    target.customNickname != null ? target.customNickname : "",
                    target.description != null ? target.description : "",
                    isAdmin,
                    isOnline,
                    target.createdModelTime,
                    target.totalPlayTime,
                    target.activeBadge != null ? target.activeBadge : "",
                    target.badgeSymbolColorMode != null ? target.badgeSymbolColorMode : "default",
                    colorHex,
                    details != null ? details.sections() : List.of(),
                    details != null ? details.hexedTopRank() : null,
                    details != null ? details.stats() : null,
                    details == null,
                    Objects.equals(viewerUuid, target.uuid),
                    isViewerAdmin,
                    Tab.OVERVIEW,
                    fromPlayersTab,
                    filter,
                    page,
                    totalCount,
                    players,
                    ""
            );
        }

        /** What has been read about the target so far, {@code null} while it is still loading. */
        public ProfileDetails details() {
            return isStatsLoading ? null : new ProfileDetails(stats, hexedTopRank, sections);
        }

        public ProfileModel withDetails(ProfileDetails details) {
            return new ProfileModel(viewerUuid, targetUuid, pid, username, nickname, customNickname, description, isTargetAdmin,
                    isTargetOnline, createdModelTime, totalPlayTime, activeBadge, badgeSymbolColorMode, playerColorHex,
                    details.sections(), details.hexedTopRank(), details.stats(), false, isSelf, isViewerAdmin, tab,
                    viewingFromPlayersTab, adminFilter, playersPage, totalOnlineCount, onlinePlayers, feedbackMessage);
        }

        /** @param details what is already loaded about {@code target}, {@code null} while it is being read */
        public ProfileModel withTarget(PlayerData target, boolean isOnline, boolean isAdmin, String colorHex,
                                      ProfileDetails details, boolean fromPlayersTab) {
            return of(viewerUuid, isViewerAdmin, target, isOnline, isAdmin, colorHex, details, fromPlayersTab,
                    adminFilter, playersPage, totalOnlineCount, onlinePlayers);
        }

        /** {@code players} on {@code page}, or on the nearest page they have. */
        public ProfileModel withPlayers(List<OnlinePlayerRow> players, int totalCount, int page) {
            return withOnlinePlayers(players).withTotalOnlineCount(totalCount)
                    .withPlayersPage(Math.clamp(page, 1, pages(players.size())));
        }

        /** How many pages the players take, at least one. */
        public int pages() {
            return pages(onlinePlayers.size());
        }

        private static int pages(int players) {
            return Math.max(1, (int) Math.ceil((double) players / PLAYERS_PER_PAGE));
        }
    }

    public sealed interface ProfileEvent {
        record SelectTab(Tab tab) implements ProfileEvent {}
        record DetailsLoaded(String targetUuid, ProfileDetails details) implements ProfileEvent {}
        /** Names the player by entity id: what a button carries is sent to the client, and a UUID must not be. */
        record InspectPlayer(int entityId) implements ProfileEvent {}
        record BackToPlayers() implements ProfileEvent {}
        record Back() implements ProfileEvent {}
        record CycleAdminFilter() implements ProfileEvent {}
        record ChangePlayersPage(int page) implements ProfileEvent {}
        record RefreshPlayers() implements ProfileEvent {}
        record OpenSettings() implements ProfileEvent {}
        record OpenAuditHistory() implements ProfileEvent {}
        record OpenAuditActions() implements ProfileEvent {}
        /** The viewer's own match history; offered on their own profile only. */
        record OpenMatches() implements ProfileEvent {}
        record Close() implements ProfileEvent {}
    }

    private final PlayerMenu playerMenu;
    private final AuditHistoryMenu auditHistoryMenu;
    private final SessionService sessionService;
    private final PlayerDisplayService playerDisplayService;
    private final PlayerProfileView view;
    private final Session session;
    private final PlayerData initialTargetData;

    /** @param details what is already loaded about the target, {@code null} while it is being read */
    public ProfileModel createInitialModel(Tab tab, ProfileDetails details) {
        // What the profile offers is drawn from this; each action asks again when it is pressed.
        boolean isViewerAdmin = session.has(PermissionNodes.PLAYERS_SETTINGS_OTHERS)
                || session.has(PermissionNodes.MODERATION_AUDIT_OTHERS);
        Session targetSession = sessionService.get(initialTargetData.uuid);
        boolean isOnline = targetSession != null && targetSession.player != null;

        return ProfileModel.of(session.data.uuid, isViewerAdmin, initialTargetData, isOnline,
                        isOnline && targetSession.player.admin,
                        PlayerSettingsUiController.resolvePlayerColorHex(session, initialTargetData), details, false,
                        AdminFilter.ALL, 1, sessionService.getCachedCount(), onlinePlayers(AdminFilter.ALL))
                .withTab(tab);
    }

    private List<OnlinePlayerRow> onlinePlayers(AdminFilter filter) {
        return sessionService.streamCached()
                .filter(s -> s != null && s.data != null && s.player != null)
                .filter(s -> filter == AdminFilter.ALL || s.player.admin == (filter == AdminFilter.ADMINS_ONLY))
                .sorted(Comparator
                        .comparing((Session s) -> playerDisplayService.resolveBaseName(s.data, s.player),
                                String.CASE_INSENSITIVE_ORDER)
                        .thenComparingInt(s -> s.data.pid))
                .map(s -> new OnlinePlayerRow(
                        s.data.uuid,
                        s.player.id,
                        s.data.pid,
                        s.data.username != null ? s.data.username : "",
                        s.data.nickname != null ? s.data.nickname : "",
                        s.data.customNickname != null ? s.data.customNickname : "",
                        s.data.activeBadge != null ? s.data.activeBadge : "",
                        s.data.badgeSymbolColorMode != null ? s.data.badgeSymbolColorMode : "default",
                        s.player.admin,
                        PlayerSettingsUiController.resolvePlayerColorHex(s, s.data)
                ))
                .toList();
    }

    @Override
    public UpdateResult<ProfileModel> update(ProfileModel model, ProfileEvent event, ControllerContext ctx) {
        return switch (event) {
            case ProfileEvent.SelectTab(Tab tab) ->
                    UpdateResult.rerender(model.withTab(tab).withFeedbackMessage(""));

            case ProfileEvent.DetailsLoaded(String targetUuid, ProfileDetails details) -> {
                if (Objects.equals(model.targetUuid(), targetUuid) && details != null) {
                    yield UpdateResult.rerender(model.withDetails(details));
                }
                yield UpdateResult.of(model);
            }

            case ProfileEvent.BackToPlayers() -> UpdateResult.rerender(model
                    .withPlayers(onlinePlayers(model.adminFilter()), sessionService.getCachedCount(), model.playersPage())
                    .withTab(Tab.PLAYERS).withFeedbackMessage(""));

            case ProfileEvent.Back() -> {
                Runnable prev = session.popHistory();
                if (prev == null) {
                    yield UpdateResult.of(model);
                }
                ctx.post(prev);
                yield UpdateResult.close(model);
            }

            case ProfileEvent.CycleAdminFilter() -> {
                AdminFilter nextFilter = model.adminFilter().next();
                yield UpdateResult.rerender(model.withAdminFilter(nextFilter)
                        .withPlayers(onlinePlayers(nextFilter), model.totalOnlineCount(), 1));
            }

            case ProfileEvent.ChangePlayersPage(int page) ->
                    UpdateResult.rerender(model.withPlayersPage(Math.clamp(page, 1, model.pages())));

            case ProfileEvent.RefreshPlayers() -> UpdateResult.rerender(
                    model.withPlayers(onlinePlayers(model.adminFilter()), sessionService.getCachedCount(), 1));

            case ProfileEvent.InspectPlayer(int entityId) -> {
                String targetUuid = shownPlayerUuid(model, entityId);
                PlayerData target = null;
                boolean isOnline = false;
                boolean isAdmin = false;
                Session s = targetUuid == null ? null : sessionService.get(targetUuid);
                if (s != null && s.data != null) {
                    target = s.data;
                    isOnline = s.player != null;
                    isAdmin = isOnline && s.player.admin;
                }
                if (target == null && Objects.equals(initialTargetData.uuid, targetUuid)) {
                    target = initialTargetData;
                    isOnline = session.player != null && Objects.equals(session.data.uuid, targetUuid);
                    isAdmin = isOnline && session.player.admin;
                }

                if (target == null) {
                    String err = t(session, "error-player-not-found");
                    yield UpdateResult.rerender(model.withFeedbackMessage("[scarlet]" + Iconc.warning + " " + err + "[]"));
                }

                String colorHex = PlayerSettingsUiController.resolvePlayerColorHex(session, target);
                yield UpdateResult.rerender(model.withTarget(target, isOnline, isAdmin, colorHex, null, true))
                        .effect(DETAILS, playerMenu.loadDetails(session, target));
            }

            case ProfileEvent.OpenSettings() -> {
                if (!model.isSelf() && !session.has(PermissionNodes.PLAYERS_SETTINGS_OTHERS)) {
                    yield UpdateResult.of(model);
                }
                playerMenu.openSettingsUi(session, currentTarget(model));
                yield UpdateResult.close(model);
            }

            case ProfileEvent.OpenAuditHistory() ->
                    openAudit(model, target -> auditHistoryMenu.history(session.data.uuid, target));

            case ProfileEvent.OpenAuditActions() ->
                    openAudit(model, target -> auditHistoryMenu.actions(session.data.uuid, target));

            case ProfileEvent.OpenMatches() -> {
                if (!model.isSelf()) {
                    yield UpdateResult.of(model);
                }
                playerMenu.openMatches(session, currentTarget(model), model.tab(), model.details());
                yield UpdateResult.close(model);
            }

            case ProfileEvent.Close() -> UpdateResult.close(model);
        };
    }

    /** The UUID behind a row of the players tab, or {@code null} for a player the tab does not list. */
    private static String shownPlayerUuid(ProfileModel model, int entityId) {
        return model.onlinePlayers().stream()
                .filter(row -> row.entityId() == entityId)
                .map(OnlinePlayerRow::uuid)
                .findFirst().orElse(null);
    }

    /** Opens one of the audit menus on the target; its back button returns to the profile as it was. */
    private UpdateResult<ProfileModel> openAudit(ProfileModel model, Consumer<PlayerData> open) {
        if (!session.has(PermissionNodes.MODERATION_AUDIT_OTHERS)) {
            return UpdateResult.of(model);
        }
        PlayerData target = currentTarget(model);
        Tab returnTab = model.tab();
        ProfileDetails cached = model.details();
        session.pushHistory(() -> playerMenu.openProfileUi(session, target, returnTab, cached));
        open.accept(target);
        return UpdateResult.close(model);
    }

    private PlayerData currentTarget(ProfileModel model) {
        if (Objects.equals(initialTargetData.uuid, model.targetUuid())) {
            return initialTargetData;
        }
        Session s = sessionService.get(model.targetUuid());
        return s != null && s.data != null ? s.data : initialTargetData;
    }

    private static final ActionRouter<ProfileEvent> ACTIONS = ActionRouter.<ProfileEvent>create()
            .on("action:close", ProfileEvent.Close::new)
            .on("action:back", ProfileEvent.Back::new)
            .on("action:settings", ProfileEvent.OpenSettings::new)
            .on("action:audit_history", ProfileEvent.OpenAuditHistory::new)
            .on("action:audit_actions", ProfileEvent.OpenAuditActions::new)
            .on("action:matches", ProfileEvent.OpenMatches::new)
            .on("action:back_to_players", ProfileEvent.BackToPlayers::new)
            .on("action:tab:overview", () -> new ProfileEvent.SelectTab(Tab.OVERVIEW))
            .on("action:tab:stats", () -> new ProfileEvent.SelectTab(Tab.STATS))
            .on("action:tab:players", () -> new ProfileEvent.SelectTab(Tab.PLAYERS))
            .on("action:filter_cycle", ProfileEvent.CycleAdminFilter::new)
            .on("action:refresh_players", ProfileEvent.RefreshPlayers::new)
            .prefix("action:page:", page -> {
                try {
                    return new ProfileEvent.ChangePlayersPage(Integer.parseInt(page));
                } catch (NumberFormatException ignored) {
                    return new ProfileEvent.RefreshPlayers();
                }
            })
            .prefixInt("action:inspect:", ProfileEvent.InspectPlayer::new);

    @Override
    public ProfileEvent parseEvent(MenuResult result) {
        return ACTIONS.parse(result);
    }

    @Override
    public VNode render(ProfileModel model) {
        return Screen.each(screen -> view.window(model, screen, session));
    }
}
