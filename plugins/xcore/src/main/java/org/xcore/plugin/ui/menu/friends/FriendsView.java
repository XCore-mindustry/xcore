package org.xcore.plugin.ui.menu.friends;

import arc.util.Strings;
import mindustry.gen.Iconc;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.service.ServerTransferService.Check;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.social.friends.Notices;
import org.xcore.plugin.social.presence.Visibility;
import org.xcore.plugin.ui.menu.friends.FriendsModel.Request;
import org.xcore.plugin.ui.menu.friends.FriendsModel.Tab;
import org.xcore.ui.Ui;
import org.xcore.ui.VNode;
import org.xcore.ui.kit.Accent;
import org.xcore.ui.kit.Kit;
import org.xcore.ui.kit.Screen;
import org.xcore.ui.kit.TextWidth;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import static com.ospx.flubundle.Bundle.args;
import static org.xcore.plugin.ui.kit.Texts.locale;
import static org.xcore.plugin.ui.kit.Texts.t;
import static org.xcore.ui.kit.Kit.GAP;

/**
 * Lays out the {@code /friends} dialog: a list of one column on every screen, since a row is a
 * player and the actions open under the one pressed.
 */
public class FriendsView {

    private static final float STRIPE = 4f;

    private final Clock clock;

    public FriendsView(Clock clock) {
        this.clock = clock;
    }

    public VNode window(FriendsModel model, Screen screen, Session session) {
        Localization local = locale(session);
        float width = screen.width();
        return Kit.window(window -> {
            window.add(Kit.header(width, "[#" + Accent.GREEN.color() + "]" + Iconc.players + "[] [white]"
                    + t(local, "friends-menu-title") + "[]  [lightgray]"
                    + t(local, "friends-menu-online", args("online", model.onlineCount(), "total", model.friends().size()))
                    + "[]")).row();
            window.add(Kit.tabs(width, "friends-tabs", tabs(model, local))).row();
            window.add(Kit.line(width, model.tab().accent)).row();
            if (model.feedback() != null && !model.feedback().isBlank()) {
                window.add(Kit.feedback(width, model.feedback(), model.success())).row();
            }
            Kit.body(window, screen, body -> {
                switch (model.tab()) {
                    case FRIENDS -> friends(body, model, screen, local);
                    case ADD -> add(body, model, screen, local);
                    case REQUESTS -> requests(body, model, screen, local);
                    case SETTINGS -> settings(body, model, screen, local);
                }
            });
            int page = model.page(), pages = model.pages();
            if (pages > 1) {
                window.add(Kit.pager(width, page + " / " + pages, page > 1 ? "action:page:" + (page - 1) : null,
                        page < pages ? "action:page:" + (page + 1) : null, null)).row();
            }
            window.add(Kit.bar(width, List.of(
                    new Kit.Action("[lightgray]" + Iconc.refresh + "[] " + t(local, "friends-menu-refresh"), "action:refresh")))).row();
        });
    }

    private static List<Kit.Tab> tabs(FriendsModel model, Localization local) {
        int requests = model.incoming().size();
        return Arrays.stream(Tab.values()).map(tab -> {
            String label = t(local, "friends-menu-tab-" + tab.name().toLowerCase());
            if (tab == Tab.FRIENDS && !model.friends().isEmpty()) label += " " + model.friends().size();
            if (tab == Tab.REQUESTS && requests > 0) label += " [#" + Accent.GOLD.color() + "]" + requests + "[]";
            return new Kit.Tab(tab.glyph, label, "action:tab:" + tab.name(), tab.accent, tab == model.tab());
        }).toList();
    }

    // Friends

    private void friends(Ui.TableBuilder body, FriendsModel model, Screen screen, Localization local) {
        float width = screen.cards();
        if (model.friends().isEmpty()) {
            body.add(Kit.note(width, t(local, "friends-menu-empty"))).row();
            return;
        }
        for (FriendRow row : model.friendsShown()) {
            boolean selected = Objects.equals(row.player().pid, model.selected());
            body.add(friendRow(row, selected, width, local)).row();
            if (selected) body.add(friendActions(row, model, width, local)).row();
        }
    }

    private VNode friendRow(FriendRow friend, boolean selected, float width, Localization local) {
        String name = name(friend.player());
        String status = status(friend, local);
        return Kit.row("action:select:" + friend.player().pid, width, selected, true, (row, inner) -> {
            float rest = inner - STRIPE - GAP;
            row.image("whiteui", l -> l.width(STRIPE).growY().padRight(GAP).color(color(friend.where())));
            row.add(Kit.text(TextWidth.fit(name, rest) + "\n" + TextWidth.fit(status, rest), rest));
        });
    }

    /** What the second line of a friend's row says. */
    String status(FriendRow friend, Localization local) {
        return switch (friend.where()) {
            case HERE -> "[lime]" + Iconc.ok + " " + t(local, "friends-menu-here") + "[]";
            case ELSEWHERE -> "[#" + Accent.BLUE.color() + "]" + Iconc.play + " " + friend.serverName() + "[]"
                    + (friend.detail().isEmpty() ? "" : " [lightgray]· " + friend.detail() + "[]");
            case ONLINE -> "[lime]●[] [lightgray]" + t(local, "friends-menu-online-somewhere") + "[]";
            case OFFLINE -> "[gray]" + (friend.seenAt() > 0
                    ? t(local, "friends-menu-seen", args("when", ago(friend.seenAt(), local)))
                    : t(local, "friends-menu-offline")) + "[]";
        };
    }

    private static String color(FriendRow.Where where) {
        return switch (where) {
            case HERE -> "84f491";
            case ELSEWHERE -> Accent.BLUE.color();
            case ONLINE -> Accent.GREEN.color();
            case OFFLINE -> "4d4e58";
        };
    }

    /** Join, invite and remove, under the friend pressed. */
    private VNode friendActions(FriendRow friend, FriendsModel model, float width, Localization local) {
        List<Kit.Action> buttons = new ArrayList<>();
        if (friend.where() == FriendRow.Where.ELSEWHERE) {
            Check join = friend.join();
            boolean allowed = join != null && join.allowed();
            String label = allowed ? "[lime]" + Iconc.play + "[] " + t(local, "friends-menu-join")
                    : "[gray]" + Iconc.cancel + " " + Strings.stripColors(t(local, join == null ? "player-servers-offline"
                    : join.refusalKey(), join == null ? args("server", friend.serverName()) : join.refusalArgs())) + "[]";
            buttons.add(new Kit.Action(label, "action:join:" + friend.player().pid, allowed));
        }
        if (friend.online() && friend.where() != FriendRow.Where.HERE) {
            buttons.add(new Kit.Action("[accent]" + Iconc.chat + "[] " + t(local, "friends-menu-invite"), "action:invite:" + friend.player().pid));
        }
        boolean confirming = Objects.equals(friend.player().pid, model.confirmRemove());
        buttons.add(new Kit.Action(confirming
                ? "[scarlet]" + Iconc.trash + " " + t(local, "friends-menu-remove-confirm") + "[]"
                : "[lightgray]" + Iconc.trash + "[] " + t(local, "friends-menu-remove"), "action:remove:" + friend.player().pid));
        return Ui.table(block -> {
            block.layout(l -> l.padBottom(GAP));
            block.add(Kit.actions(width, buttons));
        });
    }

    // Add

    /** Players on this server: a press sends them a request. */
    private static void add(Ui.TableBuilder body, FriendsModel model, Screen screen, Localization local) {
        float width = screen.cards();
        if (model.nearby().isEmpty()) {
            body.add(Kit.note(width, t(local, "friends-menu-add-empty"))).row();
            return;
        }
        body.add(Kit.note(width, t(local, "friends-menu-add-hint"))).row();
        for (PlayerData player : model.nearbyShown()) {
            body.add(Kit.row("action:add:" + player.pid, width, false, true, (row, inner) ->
                    row.add(Kit.text(TextWidth.fit("[#" + Accent.TEAL.color() + "]" + Iconc.add + "[] " + name(player), inner), inner))))
                    .row();
        }
    }

    // Requests

    private void requests(Ui.TableBuilder body, FriendsModel model, Screen screen, Localization local) {
        float width = screen.cards();
        if (model.incoming().isEmpty() && model.outgoing().isEmpty()) {
            body.add(Kit.note(width, t(local, "friends-menu-no-requests"))).row();
            return;
        }
        if (!model.incomingShown().isEmpty()) {
            body.add(Kit.card(width, Accent.GOLD, Iconc.download + " " + t(local, "friends-menu-incoming"), (content, inner) -> {
                for (Request request : model.incomingShown()) {
                    content.add(request(request, inner, local)).row();
                    content.add(Kit.actions(inner, List.of(
                            new Kit.Action("[lime]" + Iconc.ok + "[] " + t(local, "friends-menu-accept"), "action:accept:" + request.player().pid),
                            new Kit.Action("[scarlet]" + Iconc.cancel + "[] " + t(local, "friends-menu-decline"), "action:decline:" + request.player().pid)
                    ))).row();
                }
            })).row();
        }
        if (!model.outgoingShown().isEmpty()) {
            body.add(Kit.card(width, Accent.BLUE, Iconc.upload + " " + t(local, "friends-menu-outgoing"), (content, inner) -> {
                for (Request request : model.outgoingShown()) {
                    content.add(request(request, inner, local)).row();
                    content.add(Kit.actions(inner, List.of(
                            new Kit.Action("[lightgray]" + Iconc.cancel + "[] " + t(local, "friends-menu-cancel"), "action:cancel:" + request.player().pid)
                    ))).row();
                }
            })).row();
        }
    }

    private VNode request(Request request, float width, Localization local) {
        String sent = "[gray]" + t(local, "friends-menu-sent", args("when", ago(request.sentAt(), local))) + "[]";
        return Ui.table(line -> {
            line.layout(l -> l.padTop(GAP).padBottom(GAP / 2f));
            line.add(Kit.text(TextWidth.fit(name(request.player()), width) + "\n" + TextWidth.fit(sent, width), width));
        });
    }

    // Settings

    private static void settings(Ui.TableBuilder body, FriendsModel model, Screen screen, Localization local) {
        float width = screen.cards();
        var settings = model.settings();
        body.add(Kit.card(width, Accent.BLUE, Iconc.eye + " " + t(local, "friends-menu-visibility"), (content, inner) -> {
            content.add(Kit.text("[lightgray]" + t(local, "friends-menu-visibility-" + settings.visibility().id() + "-hint") + "[]", inner)).row();
            Kit.options(content, inner, "friends-visibility", Arrays.stream(Visibility.values())
                    .map(v -> new Kit.Option(t(local, "friends-menu-visibility-" + v.id()), "action:visibility:" + v.id(),
                            v == settings.visibility()))
                    .toList());
        })).row();
        body.add(Kit.card(width, Accent.GOLD, Iconc.add + " " + t(local, "friends-menu-requests"), (content, inner) ->
                Kit.options(content, inner, "friends-requests", List.of(
                        new Kit.Option(t(local, "friends-menu-requests-on"), "action:requests:on", settings.requests()),
                        new Kit.Option(t(local, "friends-menu-requests-off"), "action:requests:off", !settings.requests())))))
                .row();
        body.add(Kit.card(width, Accent.GREEN, Iconc.chat + " " + t(local, "friends-menu-notices"), (content, inner) ->
                Kit.options(content, inner, "friends-notices", Arrays.stream(Notices.values())
                        .map(n -> new Kit.Option(t(local, "friends-menu-notices-" + n.id()), "action:notices:" + n.id(),
                                n == settings.notices()))
                        .toList()))).row();
    }

    // Text

    private static String name(PlayerData player) {
        String nickname = player.nickname == null || player.nickname.isBlank() ? "?" : player.nickname;
        return "[white]" + nickname + "[] [gray]#" + player.pid + "[]";
    }

    /** "just now", "5 min ago", "3 h ago", "4 d ago". */
    String ago(long at, Localization local) {
        long minutes = Math.max(0, Duration.ofMillis(clock.millis() - at).toMinutes());
        if (minutes < 1) return t(local, "friends-time-now");
        if (minutes < 60) return t(local, "friends-time-minutes", args("count", minutes));
        if (minutes < 24 * 60) return t(local, "friends-time-hours", args("count", minutes / 60));
        return t(local, "friends-time-days", args("count", minutes / (24 * 60)));
    }
}
