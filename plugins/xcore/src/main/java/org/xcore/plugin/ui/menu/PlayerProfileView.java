package org.xcore.plugin.ui.menu;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.gen.Iconc;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.player.Badge;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.ui.kit.Accent;
import org.xcore.plugin.ui.kit.Kit;
import org.xcore.plugin.ui.kit.Screen;
import org.xcore.plugin.ui.kit.TextWidth;
import org.xcore.plugin.ui.menu.PlayerProfileUiController.ProfileModel;
import org.xcore.plugin.ui.menu.PlayerProfileUiController.Tab;
import org.xcore.ui.Ui;
import org.xcore.ui.VNode;

import java.util.ArrayList;
import java.util.List;

import static com.ospx.flubundle.Bundle.args;
import static org.xcore.plugin.ui.kit.Kit.GAP;
import static org.xcore.plugin.ui.kit.Texts.locale;
import static org.xcore.plugin.ui.kit.Texts.t;

/**
 * The window of a player's profile: the player in the header, the tabs, the tab on screen, the
 * pager of the players, and what the viewer may do. Each tab draws its own body.
 */
@Singleton
@RequiredArgsConstructor
public class PlayerProfileView {

    private final ProfileOverviewView overview;
    private final ProfileStatsView stats;
    private final ProfilePlayersView players;

    /** The window as one {@link Screen} sees it. */
    VNode window(ProfileModel model, Screen screen, Session session, boolean matchHistory) {
        float width = screen.width();
        Localization local = locale(session);
        boolean onPlayers = model.tab() == Tab.PLAYERS;

        return Kit.window(window -> {
            String title = "[orange]" + Iconc.players + "[] [white]"
                    + t(local, onPlayers ? "player-menu-players-title" : "player-stats-title") + "[]";
            String status = onPlayers ? ""
                    : "\n" + identity(model, local, width - 2f * Kit.MARGIN) + "  "
                    + t(local, model.isTargetOnline() ? "player-stats-status-online" : "player-stats-status-offline");
            window.add(Kit.header(width, title + status)).row();

            window.add(Kit.tabs(width, "profile_tabs", List.of(
                    new Kit.Tab(Iconc.admin, t(local, "player-stats-tab-overview"), "action:tab:overview",
                            accent(Tab.OVERVIEW), model.tab() == Tab.OVERVIEW),
                    new Kit.Tab(Iconc.chartBar, t(local, "player-stats-tab-stats"), "action:tab:stats",
                            accent(Tab.STATS), model.tab() == Tab.STATS),
                    new Kit.Tab(Iconc.players,
                            t(local, "player-stats-tab-players", args("count", model.totalOnlineCount())), "action:tab:players",
                            accent(Tab.PLAYERS), onPlayers)))).row();
            window.add(Kit.line(width, accent(model.tab()))).row();

            Kit.body(window, screen, body -> {
                switch (model.tab()) {
                    case OVERVIEW -> overview.render(body, model, screen, local);
                    case STATS -> stats.render(body, model, screen, local);
                    case PLAYERS -> players.render(body, model, screen, local);
                }
            });

            if (onPlayers) {
                int pages = model.pages();
                int page = Math.clamp(model.playersPage(), 1, pages);
                window.add(Kit.pager(width, page + " / " + pages,
                        page > 1 ? "action:page:" + (page - 1) : null,
                        page < pages ? "action:page:" + (page + 1) : null,
                        "action:refresh_players")).row();
            }

            if (model.feedbackMessage() != null && !model.feedbackMessage().isBlank()) {
                window.add(Ui.table(feedback -> {
                    feedback.layout(l -> l.padTop(GAP));
                    feedback.add(Kit.feedback(width, model.feedbackMessage(), false));
                })).row();
            }

            List<Kit.Action> actions = actions(model, local, session, matchHistory);
            if (!actions.isEmpty()) {
                window.add(Ui.table(bar -> {
                    bar.layout(l -> l.padTop(GAP));
                    bar.add(Kit.actions(width, actions));
                })).row();
            }
        });
    }

    private static Accent accent(Tab tab) {
        return switch (tab) {
            case OVERVIEW -> Accent.GOLD;
            case STATS -> Accent.BLUE;
            case PLAYERS -> Accent.GREEN;
        };
    }

    /** The way back, and what the viewer may do with the profile on screen. The client's own button closes the dialog. */
    private static List<Kit.Action> actions(ProfileModel model, Localization local, Session session, boolean matchHistory) {
        List<Kit.Action> actions = new ArrayList<>();
        if (session.hasHistory()) {
            actions.add(new Kit.Action("[lightgray]" + Iconc.left + "[] " + t(local, "back"), "action:back"));
        } else if (model.viewingFromPlayersTab() && model.tab() != Tab.PLAYERS) {
            actions.add(new Kit.Action("[lightgray]" + Iconc.left + "[] " + t(local, "back"), "action:back_to_players"));
        }
        if (model.tab() != Tab.PLAYERS) {
            if (model.isSelf() && matchHistory) {
                actions.add(new Kit.Action("[accent]" + Iconc.list + "[] " + t(local, "player-stats-btn-matches"),
                        "action:matches"));
            }
            if (model.isSelf() || model.isViewerAdmin()) {
                actions.add(new Kit.Action("[accent]" + Iconc.settings + "[] " + t(local, "player-stats-btn-settings"),
                        "action:settings"));
            }
            if (model.isViewerAdmin()) {
                actions.add(new Kit.Action("[sky]" + Iconc.list + "[] " + t(local, "player-stats-btn-audit"),
                        "action:audit_history"));
                actions.add(new Kit.Action("[scarlet]" + Iconc.hammer + "[] " + t(local, "audit-menu-actions-open"),
                        "action:audit_actions"));
            }
        }
        return actions;
    }

    /**
     * The admin mark, the badge, the name in its own colours, the username and the player's number,
     * for a label of {@code room}.
     */
    static String identity(ProfileModel model, Localization local, float room) {
        StringBuilder identity = new StringBuilder();
        if (model.isTargetAdmin()) {
            identity.append("[scarlet]<").append(Iconc.admin).append(' ').append(t(local, "admin")).append(">[] ");
        }
        appendName(identity, model.activeBadge(), model.badgeSymbolColorMode(), model.playerColorHex(),
                model.customNickname(), model.nickname(), "[accent]", local);
        appendUsername(identity, model.username(), room);
        return identity.append(" [gray]#").append(model.pid()).append("[]").toString();
    }

    /** A username has nowhere to break, and the longest is wider than a card of a phone. */
    static void appendUsername(StringBuilder text, String username, float room) {
        if (username != null && !username.isBlank()) {
            text.append(" [gold]@[accent]")
                    .append(TextWidth.fit(TextWidth.escape(username), room - TextWidth.of("@")))
                    .append("[]");
        }
    }

    static void appendName(StringBuilder text, String badgeId, String badgeColorMode, String colorHex,
                                   String customNickname, String nickname, String color, Localization local) {
        if (badgeId != null && !badgeId.isBlank()) {
            Badge badge = Badge.byId(badgeId);
            if (badge != null) {
                text.append(PlayerSettingsUiController.renderBadgeTagExact(badge, badgeColorMode, colorHex)).append(' ');
            }
        }
        String name = customNickname != null && !customNickname.isBlank()
                ? customNickname
                : (nickname != null && !nickname.isBlank() ? nickname : t(local, "player-menu-player"));
        // A name that brings its own colours keeps them.
        text.append(name.startsWith("[") ? "" : color).append(name).append("[]");
    }
}
