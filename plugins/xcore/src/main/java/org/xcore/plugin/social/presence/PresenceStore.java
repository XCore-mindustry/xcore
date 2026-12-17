package org.xcore.plugin.social.presence;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionStage;

/**
 * Live presence shared by every server of the network. Entries expire on their own, so a
 * server that crashes stops claiming its players within {@link #TTL_SECONDS}.
 */
public interface PresenceStore {

    /** How long an entry lives without a refresh. */
    long TTL_SECONDS = 90;

    /** How long a player who left is remembered, so a quick reconnect or a server switch is no news. */
    long LINGER_SECONDS = 60;

    /**
     * Records the player on {@code presence.server()} and returns the server they were on, or
     * had left less than {@link #LINGER_SECONDS} ago; {@code null} when there was none.
     */
    CompletionStage<String> claim(Presence presence);

    /**
     * Marks the player as gone from {@code server}, unless another server has claimed them
     * since: a player who switches servers can be claimed by the new one first.
     */
    CompletionStage<Boolean> release(String uuid, String server);

    /** Extends the entries of players still on their server, and recreates lost ones. */
    CompletionStage<Integer> refresh(List<Presence> presences);

    /** The players of {@code uuids} who are online, by uuid. Players who are not are absent. */
    CompletionStage<Map<String, Presence>> find(Collection<String> uuids);
}
