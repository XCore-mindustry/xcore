package org.xcore.plugin.event.handler;

import lombok.RequiredArgsConstructor;
import mindustry.gen.Call;
import mindustry.gen.Player;
import org.xcore.plugin.cases.CaseNotice;
import org.xcore.plugin.cases.CaseNoticeService;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.service.PrivateMessageService;
import org.xcore.plugin.service.moderation.warn.WarnNotifier;
import org.xcore.plugin.session.Session;

import java.util.List;

import static com.ospx.flubundle.Bundle.args;

@RequiredArgsConstructor
final class JoinNotifications {
    private final PrivateMessageService privateMessageService;
    private final CaseNoticeService caseNotices;
    private final WarnNotifier warns;
    private final TomlSecretsConfig secretsConfig;

    record Pending(long unreadMessages, List<CaseNotice> notices) {}

    Pending prepare(String uuid) {
        return new Pending(privateMessageService.countUnread(uuid), caseNotices.prepareJoin(uuid));
    }

    void welcome(Player player, Localization locale, boolean revokeAdmin) {
        if (locale != null) {
            locale.send("welcome", args("serverName", mindustry.net.Administration.Config.serverName.string()));
        }

        if (player.con != null) {
            Call.clientPacketReliable(player.con, "adm_mod_begin", "");
        }

        if (revokeAdmin && locale != null) {
            locale.send("error-ip-changed", args());
        }
    }

    void deliver(Player player, Session session, Localization locale, boolean firstJoin, Pending prepared) {
        if (firstJoin && player.con != null) {
            if (secretsConfig.externalLinks != null && secretsConfig.externalLinks.discordUrl != null) {
                Call.openURI(player.con, secretsConfig.externalLinks.discordUrl);
            }
        }

        if (prepared.unreadMessages() > 0 && locale != null) {
            locale.send("private-message-join-notification", args("count", prepared.unreadMessages()));
        }
        caseNotices.completeJoin(session, prepared.notices());
        warns.show(session);
    }
}
