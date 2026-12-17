package org.xcore.plugin.ui.menu.friends;

import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.service.ServerRegistryService.ServerStatus;
import org.xcore.plugin.service.ServerTransferService.Check;
import org.xcore.plugin.social.presence.Presence;
import org.xcore.plugin.social.presence.Visibility;

import java.util.Comparator;
import java.util.Optional;
import java.util.function.Function;

/**
 * One friend as the friends list shows them. Everything a friend's privacy hides is decided here
 * and nowhere else: the server only when they show it, the last time seen only when they are not
 * hidden.
 *
 * @param where      where the friend is, as far as the viewer may know
 * @param serverName the server's display name; empty unless {@code where} is {@link Where#ELSEWHERE}
 * @param detail     mode, map and players of that server; may be empty
 * @param seenAt     when the friend was last seen, epoch milliseconds; 0 when unknown or hidden
 * @param join       whether the viewer can join them; {@code null} unless {@code where} is {@link Where#ELSEWHERE}
 */
public record FriendRow(PlayerData player, Where where, String serverName, String detail, long seenAt, Check join) {

    public enum Where {
        /** On the viewer's own server. */
        HERE,
        /** On another server they let friends see. */
        ELSEWHERE,
        /** Online, without showing where. */
        ONLINE,
        OFFLINE
    }

    /** Here first, then elsewhere by server, then online, then offline by who was seen last. */
    public static final Comparator<FriendRow> ORDER = Comparator
            .comparing(FriendRow::where)
            .thenComparing(FriendRow::serverName)
            .thenComparing(Comparator.comparingLong(FriendRow::seenAt).reversed())
            .thenComparing(row -> row.player().nickname == null ? "" : row.player().nickname, String.CASE_INSENSITIVE_ORDER);

    /**
     * @param presence where the friend is, or {@code null} when offline or hidden
     * @param here     the viewer's server
     * @param servers  the servers of the network by name
     * @param check    whether the viewer could move to a server
     */
    public static FriendRow of(PlayerData player, Presence presence, String here,
                               Function<String, Optional<ServerStatus>> servers, Function<String, Check> check) {
        if (presence == null || !presence.visible()) {
            boolean hidden = Visibility.parse(player.friendVisibility) == Visibility.HIDDEN;
            return new FriendRow(player, Where.OFFLINE, "", "", hidden ? 0L : player.editModelTime, null);
        }
        if (!presence.showsServer()) return new FriendRow(player, Where.ONLINE, "", "", 0L, null);
        if (presence.server().equalsIgnoreCase(here)) return new FriendRow(player, Where.HERE, "", "", 0L, null);

        Optional<ServerStatus> server = servers.apply(presence.server());
        String name = server.map(status -> status.template().name()).orElse(presence.server());
        String detail = server.map(FriendRow::detail).orElse("");
        return new FriendRow(player, Where.ELSEWHERE, name, detail, 0L, check.apply(presence.server()));
    }

    public String uuid() {
        return player.uuid;
    }

    public boolean online() {
        return where != Where.OFFLINE;
    }

    private static String detail(ServerStatus status) {
        StringBuilder detail = new StringBuilder();
        if (status.mode() != null && !status.mode().isBlank()) detail.append(status.mode());
        if (status.currentMap() != null && !status.currentMap().isBlank() && !"-".equals(status.currentMap())) {
            if (!detail.isEmpty()) detail.append(" · ");
            detail.append(status.currentMap());
        }
        if (!detail.isEmpty()) detail.append(" · ");
        detail.append(status.onlinePlayers()).append('/').append(status.maxPlayers());
        return detail.toString();
    }
}
