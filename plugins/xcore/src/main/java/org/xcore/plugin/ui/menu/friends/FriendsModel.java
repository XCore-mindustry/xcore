package org.xcore.plugin.ui.menu.friends;

import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.social.friends.Notices;
import org.xcore.plugin.social.presence.Visibility;
import org.xcore.plugin.ui.kit.Accent;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import mindustry.gen.Iconc;

/**
 * What the friends menu shows.
 *
 * @param nearby        players on this server the viewer can send a request to
 * @param selected      the friend whose actions are open, or {@code null}
 * @param confirmRemove the friend the viewer pressed "remove" for once, or {@code null}
 * @param feedback      the answer to the last action, or {@code null}
 */
public record FriendsModel(Tab tab, List<FriendRow> friends, List<Request> incoming, List<Request> outgoing,
                           List<PlayerData> nearby, Settings settings, String selected, String confirmRemove, String feedback, boolean success) {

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
        public String uuid() {
            return player.uuid;
        }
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
    }

    public long onlineCount() {
        return friends.stream().filter(FriendRow::online).count();
    }

    public Optional<PlayerData> player(String uuid) {
        return Stream.concat(friends.stream().map(FriendRow::player),
                        Stream.concat(Stream.concat(incoming.stream(), outgoing.stream()).map(Request::player), nearby.stream()))
                .filter(player -> player.uuid.equals(uuid))
                .findFirst();
    }

    public FriendsModel withTab(Tab tab) {
        return new FriendsModel(tab, friends, incoming, outgoing, nearby, settings, null, null, null, false);
    }

    public FriendsModel withSelected(String uuid) {
        String next = uuid.equals(selected) ? null : uuid;
        return new FriendsModel(tab, friends, incoming, outgoing, nearby, settings, next, null, null, false);
    }

    public FriendsModel withConfirmRemove(String uuid) {
        return new FriendsModel(tab, friends, incoming, outgoing, nearby, settings, selected, uuid, null, false);
    }

    public FriendsModel withSettings(Settings settings, String feedback) {
        return new FriendsModel(tab, friends, incoming, outgoing, nearby, settings, selected, null, feedback, true);
    }

    public FriendsModel withFeedback(String feedback, boolean success) {
        return new FriendsModel(tab, friends, incoming, outgoing, nearby, settings, selected, confirmRemove, feedback, success);
    }
}
