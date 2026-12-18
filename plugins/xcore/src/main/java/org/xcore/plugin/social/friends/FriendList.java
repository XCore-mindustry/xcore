package org.xcore.plugin.social.friends;

import org.xcore.plugin.model.PlayerData;

import java.util.List;
import java.util.stream.Stream;

/**
 * A player's friends and open requests, each with the other player's stored data.
 * Requests from players the viewer blocked are left out.
 */
public record FriendList(List<Entry> friends, List<Entry> incoming, List<Entry> outgoing) {

    public record Entry(Friendship friendship, PlayerData player) {
        public String uuid() {
            return player.uuid;
        }
    }

    public static FriendList empty() {
        return new FriendList(List.of(), List.of(), List.of());
    }

    public List<String> friendUuids() {
        return friends.stream().map(Entry::uuid).toList();
    }

    public Stream<Entry> all() {
        return Stream.of(friends, incoming, outgoing).flatMap(List::stream);
    }
}
