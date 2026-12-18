package org.xcore.plugin.social.presence;

/**
 * Where a player is right now, as the network knows it.
 *
 * @param uuid       the player
 * @param pid        their public id
 * @param server     the server they play on
 * @param since      when they joined that server, epoch milliseconds
 * @param visibility what their friends may see
 */
public record Presence(String uuid, int pid, String server, long since, Visibility visibility) {

    /** Whether a friend may know this player is online at all. */
    public boolean visible() {
        return visibility != Visibility.HIDDEN;
    }

    /** Whether a friend may know, and join, the server. */
    public boolean showsServer() {
        return visibility == Visibility.SERVER;
    }
}
