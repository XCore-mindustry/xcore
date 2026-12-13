package org.xcore.plugin.ui.menu;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.gen.Iconc;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.ui.kit.Kit;
import org.xcore.plugin.ui.kit.Screen;
import org.xcore.plugin.ui.kit.TextWidth;
import org.xcore.plugin.ui.menu.PlayerProfileUiController.OnlinePlayerRow;
import org.xcore.plugin.ui.menu.PlayerProfileUiController.ProfileModel;
import org.xcore.ui.Ui;

import java.util.List;
import java.util.Objects;

import static org.xcore.plugin.ui.kit.Kit.GAP;
import static org.xcore.plugin.ui.kit.Texts.t;
import static org.xcore.plugin.ui.menu.PlayerProfileUiController.PLAYERS_PER_PAGE;

/** The players tab of a profile: who is online, a page at a time, as rows that open their profiles. */
@Singleton
@RequiredArgsConstructor
public class ProfilePlayersView {

    void render(Ui.TableBuilder body, ProfileModel model, Screen screen, Localization local) {
        float width = screen.cards();
        int page = Math.clamp(model.playersPage(), 1, model.pages());

        // Who is shown: everyone, the admins or the rest. A press steps to the next.
        body.add(Ui.table(filter -> {
            filter.layout(l -> l.padBottom(GAP));
            filter.add(Kit.button(new Kit.Action("[accent]" + Iconc.filter + "[] " + t(local, switch (model.adminFilter()) {
                case ALL -> "player-stats-filter-all";
                case ADMINS_ONLY -> "player-stats-filter-admins";
                case NON_ADMINS -> "player-stats-filter-non-admins";
            }), "action:filter_cycle"), width));
        })).row();

        List<OnlinePlayerRow> shown = model.onlinePlayers().stream()
                .skip((long) (page - 1) * PLAYERS_PER_PAGE)
                .limit(PLAYERS_PER_PAGE)
                .toList();
        if (shown.isEmpty()) {
            body.add(Kit.note(width, t(local, "player-menu-players-empty"))).row();
            return;
        }
        for (OnlinePlayerRow player : shown) {
            // The whole row opens the player's profile.
            body.add(Kit.row("action:inspect:" + player.uuid(), width,
                    Objects.equals(player.uuid(), model.viewerUuid()), true, (row, inner) -> {
                        StringBuilder name = new StringBuilder("[lime]\u25cf[] ");
                        if (player.isAdmin()) {
                            name.append("[scarlet]<").append(Iconc.admin).append(">[] ");
                        }
                        PlayerProfileView.appendName(name, player.activeBadge(), player.badgeSymbolColorMode(), player.playerColorHex(),
                                player.customNickname(), player.nickname(), "[white]", local);
                        PlayerProfileView.appendUsername(name, player.username(), inner);
                        name.append(" [gray]#").append(player.pid()).append("[]");
                        row.add(Kit.text(TextWidth.fit(name.toString(), inner), inner));
                    })).row();
        }
    }
}
