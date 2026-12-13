package org.xcore.plugin.command.controller.client;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.incendo.cloud.annotations.Argument;
import org.incendo.cloud.annotations.Command;
import org.xcore.plugin.cloud.XCoreSender;
import org.xcore.plugin.command.controller.CloudClientController;
import org.xcore.plugin.player.Badge;
import org.xcore.plugin.service.PlayerProfileSettingsService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.ui.menu.PlayerMenu;

import static com.ospx.flubundle.Bundle.args;

@Singleton
@RequiredArgsConstructor
public class BadgeController implements CloudClientController {

    private final SessionService sessionService;
    private final PlayerMenu playerMenu;
    private final PlayerProfileSettingsService profileSettings;

    @Command("badge")
    public void badge(XCoreSender sender) {
        Session session = resolveSession(sender, sessionService);
        if (session == null || session.data == null) return;
        playerMenu.badges(sender.player().uuid(), session.data);
    }

    @Command("badge clear")
    public void clear(XCoreSender sender) {
        Session session = resolveSession(sender, sessionService);
        if (session == null || session.data == null) return;

        profileSettings.updateActiveBadge(session.data, "", true, true);
        session.locale().send("badge-clear-success", args());
    }

    @Command("badge set <id>")
    public void set(XCoreSender sender, @Argument("id") String id) {
        Session session = resolveSession(sender, sessionService);
        if (session == null || session.data == null) return;

        Badge badge = Badge.byId(id);
        if (badge == null) {
            session.locale().send("error-badge-not-found", args("badge", id));
            return;
        }

        if (!badge.selectable()) {
            session.locale().send("error-badge-not-selectable", args("badge", session.locale().t(badge.nameKey())));
            return;
        }

        if (session.data.unlockedBadges == null || !session.data.unlockedBadges.contains(badge.id())) {
            session.locale().send("error-badge-not-unlocked", args("badge", session.locale().t(badge.nameKey())));
            return;
        }

        profileSettings.updateActiveBadge(session.data, badge.id(), true, true);
        session.locale().send("badge-set-success", args("badge", session.locale().t(badge.nameKey())));
    }
}
