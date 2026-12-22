package org.xcore.plugin.ui.menu.messages;

import arc.util.Strings;
import lombok.RequiredArgsConstructor;
import mindustry.gen.Iconc;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.PrivateMessage;
import org.xcore.plugin.service.PrivateMessageService.InboxPage;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.ui.menu.ProfileOverviewView;
import org.xcore.plugin.ui.menu.messages.MessagesModel.View;
import org.xcore.ui.Ui;
import org.xcore.ui.VNode;
import org.xcore.ui.kit.Accent;
import org.xcore.ui.kit.Kit;
import org.xcore.ui.kit.Screen;
import org.xcore.ui.kit.TextWidth;

import java.util.List;

import static com.ospx.flubundle.Bundle.args;
import static org.xcore.plugin.ui.kit.Texts.locale;
import static org.xcore.plugin.ui.kit.Texts.t;
import static org.xcore.ui.kit.Kit.GAP;

/** Lays out the private messages dialog: one column on every screen, as a list of messages is read. */
@RequiredArgsConstructor
final class MessagesView {

    static final String FIELD_TO = "field_to";
    static final String FIELD_TEXT = "field_text";

    private static final float STRIPE = 4f;
    private static final String READ_STRIPE = "4d4e58";
    /** What the client's text field holds at most. */
    private static final int FIELD_LIMIT = 1000;

    private final Session session;
    /** Blocked players on a page. */
    private final int perPage;
    private final int maxLength;

    VNode window(MessagesModel model, List<PlayerData> here, Screen screen) {
        Localization local = locale(session);
        float width = screen.width();
        return Kit.window(window -> {
            window.add(Kit.header(width, "[accent]" + Iconc.chat + "[] " + t(local, "private-message-menu-title") + "[]\n"
                    + "[lightgray]" + subtitle(model.inbox(), local) + "[]")).row();
            window.add(Kit.tabs(width, "messages_tabs", List.of(
                    new Kit.Tab(Iconc.chat, t(local, "private-message-inbox"), "action:inbox:1", Accent.GOLD,
                            model.view() == View.INBOX || model.view() == View.MESSAGE),
                    new Kit.Tab(Iconc.pencil, t(local, "private-message-write"), "action:compose", Accent.GREEN,
                            model.view() == View.COMPOSE),
                    new Kit.Tab(Iconc.lock, t(local, "private-message-blocked"), "action:blocked", Accent.RED,
                            model.view() == View.BLOCKED)))).row();
            window.add(Kit.line(width, switch (model.view()) {
                case INBOX, MESSAGE -> Accent.GOLD;
                case COMPOSE -> Accent.GREEN;
                case BLOCKED -> Accent.RED;
            })).row();
            if (model.feedback() != null) {
                window.add(Kit.feedback(width, model.feedback(), model.success())).row();
            }
            Kit.body(window, screen, body -> {
                switch (model.view()) {
                    case INBOX -> inbox(body, model.inbox(), screen.cards(), local);
                    case MESSAGE -> message(body, model, screen.cards(), local);
                    case COMPOSE -> compose(body, model, here, screen.cards(), local);
                    case BLOCKED -> blocked(body, model, screen.cards(), local);
                }
            });
            switch (model.view()) {
                case INBOX -> pager(window, width, model.inbox().page(), model.inbox().pages(), "action:inbox:");
                case BLOCKED -> pager(window, width, model.blockedPage(), pages(model.blocked()), "action:blocked:");
                case MESSAGE -> window.add(Kit.bar(width, List.of(new Kit.Action("[lightgray]" + Iconc.left + "[] "
                        + t(local, "private-message-inbox"), "action:inbox:" + model.inbox().page())))).row();
                case COMPOSE -> {
                }
            }
        });
    }

    private static String subtitle(InboxPage inbox, Localization local) {
        return inbox.unread() > 0 ? t(local, "private-message-unread", args("count", inbox.unread()))
                : t(local, "private-message-no-unread");
    }

    private static void pager(Ui.TableBuilder window, float width, int page, int pages, String action) {
        if (pages <= 1) return;
        window.add(Kit.pager(width, page + " / " + pages, page > 1 ? action + (page - 1) : null,
                page < pages ? action + (page + 1) : null, null)).row();
    }

    private static void inbox(Ui.TableBuilder body, InboxPage inbox, float width, Localization local) {
        if (inbox.messages().isEmpty()) {
            body.add(Kit.note(width, Strings.stripColors(t(local, "private-message-menu-empty")))).row();
            return;
        }
        for (PrivateMessage message : inbox.messages()) {
            boolean unread = message.readAt <= 0;
            body.add(Kit.row("action:read:" + message.id.toHexString(), width, false, true, (row, inner) -> {
                float rest = inner - STRIPE - GAP;
                String date = date(message, local);
                float when = TextWidth.of(date) + 2f;
                float who = rest - when - GAP;
                row.image("whiteui", l -> l.width(STRIPE).growY().padRight(GAP)
                        .color(unread ? Accent.GOLD.color() : READ_STRIPE));
                row.add(Ui.table(lines -> {
                    lines.add(Ui.table(top -> {
                        top.add(Kit.text(TextWidth.fit(author(message), who), who));
                        top.add(Kit.right("[gray]" + date + "[]", when + GAP));
                    })).row();
                    lines.add(Kit.text(TextWidth.fit((unread ? "[white]" : "[lightgray]")
                            + message.message.replaceAll("\\s+", " ") + "[]", rest), rest)).row();
                }));
            })).row();
        }
    }

    private void message(Ui.TableBuilder body, MessagesModel model, float width, Localization local) {
        PrivateMessage message = model.opened();
        body.add(Kit.card(width, Accent.GOLD, TextWidth.fit(author(message), width - 2f * Kit.BAND_MARGIN),
                (content, inner) -> {
                    content.add(Kit.text(TextWidth.breakWords("[white]" + message.message + "[]", inner), inner)).row();
                    content.add(Kit.right("[gray]" + date(message, local) + "[]", inner)).row();
                })).row();
        body.add(Kit.card(width, Accent.GREEN, Iconc.pencil + " " + t(local, "private-message-reply-title"),
                (content, inner) -> {
                    textField(content, model.text(), inner, "action:reply", local);
                    content.add(Kit.button(send(local, "action:reply"), inner)).row();
                })).row();
        body.add(Kit.actions(width, List.of(
                new Kit.Action(model.confirmDelete()
                        ? "[scarlet]" + Iconc.trash + " " + t(local, "private-message-delete-confirm") + "[]"
                        : "[lightgray]" + Iconc.trash + "[] " + t(local, "private-message-delete"), "action:delete"),
                new Kit.Action("[lightgray]" + Iconc.lock + "[] " + t(local, isBlocked(session.data, message)
                        ? "private-message-unblock" : "private-message-block"), "action:block")))).row();
    }

    /** Whom to write to and what; the players here are a press away, so nobody has to know an id. */
    private void compose(Ui.TableBuilder body, MessagesModel model, List<PlayerData> here, float width, Localization local) {
        body.add(Kit.card(width, (content, inner) -> {
            content.add(Kit.text("[lightgray]" + t(local, "private-message-to") + "[]", inner)).row();
            content.field(FIELD_TO, f -> f.value(model.to()).hint(t(local, "private-message-to-hint")).maxLength(64)
                    .layout(l -> l.width(inner).height(Kit.FIELD_HEIGHT).padBottom(GAP))).row();
            content.add(Kit.text("[lightgray]" + t(local, "private-message-compose-body-title") + "[]", inner)).row();
            textField(content, model.text(), inner, "action:send", local);
            content.add(Kit.button(send(local, "action:send"), inner)).row();
        })).row();
        if (here.isEmpty()) return;
        body.add(Kit.card(width, Accent.TEAL, Iconc.players + " " + t(local, "private-message-here"), (content, inner) -> {
            for (PlayerData player : here) {
                boolean chosen = model.to().equals("#" + player.pid);
                content.add(Kit.row("action:to:" + player.pid, inner, chosen, true, (row, space) ->
                        row.add(Kit.text(TextWidth.fit(name(player), space), space)))).row();
            }
        })).row();
    }

    private void blocked(Ui.TableBuilder body, MessagesModel model, float width, Localization local) {
        body.add(Kit.note(width, model.blocked().isEmpty()
                ? Strings.stripColors(t(local, "private-message-blocked-empty")) : t(local, "private-message-blocked-hint"))).row();
        int from = (model.blockedPage() - 1) * perPage;
        for (PlayerData player : model.blocked().stream().skip(from).limit(perPage).toList()) {
            body.add(Kit.row("action:unblock:" + player.pid, width, false, true, (row, inner) -> {
                String action = "[accent]" + Iconc.lockOpen + "[] [lightgray]" + t(local, "private-message-unblock-short") + "[]";
                float button = TextWidth.of(action) + 2f;
                float who = inner - button - GAP;
                row.add(Kit.text(TextWidth.fit(name(player), who), who));
                row.add(Kit.right(action, button + GAP));
            })).row();
        }
    }

    int pages(List<PlayerData> players) {
        return Math.max(1, (players.size() + perPage - 1) / perPage);
    }

    static boolean isBlocked(PlayerData viewer, PrivateMessage message) {
        return viewer.blockedPrivateUuids != null && viewer.blockedPrivateUuids.contains(message.fromUuid);
    }

    private void textField(Ui.TableBuilder content, String text, float width, String enter, Localization local) {
        content.field(FIELD_TEXT, f -> f.value(text).hint(t(local, "private-message-text-hint"))
                .maxLength(Math.clamp(maxLength, 1, FIELD_LIMIT)).enter(enter)
                .layout(l -> l.width(width).height(Kit.FIELD_HEIGHT).padBottom(GAP))).row();
    }

    private static Kit.Action send(Localization local, String action) {
        return new Kit.Action("[accent]" + Iconc.play + "[] " + t(local, "private-message-send"), action);
    }

    private static String author(PrivateMessage message) {
        return "[white]" + message.fromName + "[] [gray]#" + message.fromPid + "[]";
    }

    private static String name(PlayerData player) {
        String nickname = player.nickname == null || player.nickname.isBlank() ? "?" : player.nickname;
        return "[white]" + nickname + "[] [gray]#" + player.pid + "[]";
    }

    private static String date(PrivateMessage message, Localization local) {
        return ProfileOverviewView.matchDate(message.createdModelTime, System.currentTimeMillis(), local, true);
    }
}
