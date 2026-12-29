package org.xcore.plugin.ui.menu.friends;

import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.PlayerPids;
import org.xcore.plugin.social.friends.Notices;
import org.xcore.plugin.social.presence.Visibility;
import org.xcore.ui.kit.Accent;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

import mindustry.gen.Iconc;

/**
 * What the friends menu shows.
 *
 * @param page          the page of the tab's list on screen, from 1
 * @param nearby        players on this server the viewer can send a request to
 * @param selected      the PID of the friend whose actions are open, or {@code null}
 * @param confirmRemove the PID of the friend the viewer pressed "remove" for once, or {@code null}
 * @param feedback      the answer to the last action, or {@code null}
 */
public record FriendsModel(Tab tab, int page, List<FriendRow> friends, List<Request> incoming, List<Request> outgoing,
                           List<PlayerData> nearby, Settings settings, Integer selected, Integer confirmRemove, String feedback, boolean success) {

    /** Rows on a page: a longer list does not fit in one packet of the dialog. */
    static final int PER_PAGE = 20;

    public enum Tab {
        FRIENDS(Iconc.players, Accent.GREEN),
        ADD(Iconc.add, Accent.TEAL),
        REQUESTS(Iconc.inbox, Accent.GOLD),
        SETTINGS(Iconc.settings, Accent.BLUE);

        final char glyph;
        final Accent accent;

        Tab(char glyph, Accent accent) {
            this.glyph = glyph;
            this.accent = accent;
        }
    }

    /** A request with the other player, and when it was sent. */
    public record Request(PlayerData player, long sentAt) {
    }

    public record Settings(Visibility visibility, boolean requests, Notices notices) {
        public static Settings of(PlayerData data) {
            return new Settings(Visibility.parse(data.friendVisibility), !Boolean.FALSE.equals(data.friendRequests),
                    Notices.parse(data.friendNotices));
        }
    }

    public FriendsModel {
        friends = List.copyOf(friends);
        incoming = List.copyOf(incoming);
        outgoing = List.copyOf(outgoing);
        nearby = List.copyOf(nearby);
        page = Math.clamp(page, 1, pages(tab, friends, incoming, outgoing, nearby));
    }

    private static int pages(Tab tab, List<?> friends, List<?> incoming, List<?> outgoing, List<?> nearby) {
        int rows = switch (tab) {
            case FRIENDS -> friends.size();
            case ADD -> nearby.size();
            case REQUESTS -> incoming.size() + outgoing.size();
            case SETTINGS -> 0;
        };
        return Math.max(1, Math.ceilDiv(rows, PER_PAGE));
    }

    /** Pages of the open tab. */
    public int pages() {
        return pages(tab, friends, incoming, outgoing, nearby);
    }

    public List<FriendRow> friendsShown() {
        return shown(friends, 0);
    }

    public List<PlayerData> nearbyShown() {
        return shown(nearby, 0);
    }

    public List<Request> incomingShown() {
        return shown(incoming, 0);
    }

    /** The sent requests follow the received ones, so both share the pages. */
    public List<Request> outgoingShown() {
        return shown(outgoing, incoming.size());
    }

    /** The part of {@code rows} on the page, when {@code before} other rows stand above them. */
    private <T> List<T> shown(List<T> rows, int before) {
        int from = (page - 1) * PER_PAGE - before;
        return rows.subList(Math.clamp(from, 0, rows.size()), Math.clamp(from + PER_PAGE, 0, rows.size()));
    }

    public long onlineCount() {
        return friends.stream().filter(FriendRow::online).count();
    }

    /** The player of the dialog with this PID; nobody when it is not assigned. */
    public Optional<PlayerData> player(int pid) {
        return Stream.concat(friends.stream().map(FriendRow::player),
                        Stream.concat(Stream.concat(incoming.stream(), outgoing.stream()).map(Request::player), nearby.stream()))
                .filter(player -> PlayerPids.isAssigned(pid) && player.pid == pid)
                .findFirst();
    }

    public FriendsModel withTab(Tab tab) {
        return new FriendsModel(tab, 1, friends, incoming, outgoing, nearby, settings, null, null, null, false);
    }

    public FriendsModel withPage(int page) {
        return new FriendsModel(tab, page, friends, incoming, outgoing, nearby, settings, null, null, null, false);
    }

    public FriendsModel withSelected(int pid) {
        Integer next = Objects.equals(pid, selected) ? null : pid;
        return new FriendsModel(tab, page, friends, incoming, outgoing, nearby, settings, next, null, null, false);
    }

    public FriendsModel withConfirmRemove(int pid) {
        return new FriendsModel(tab, page, friends, incoming, outgoing, nearby, settings, selected, pid, null, false);
    }

    public FriendsModel withSettings(Settings settings, String feedback) {
        return new FriendsModel(tab, page, friends, incoming, outgoing, nearby, settings, selected, null, feedback, true);
    }

    public FriendsModel withFeedback(String feedback, boolean success) {
        return new FriendsModel(tab, page, friends, incoming, outgoing, nearby, settings, selected, confirmRemove, feedback, success);
    }
}
