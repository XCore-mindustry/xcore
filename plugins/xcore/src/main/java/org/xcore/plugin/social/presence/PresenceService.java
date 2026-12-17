package org.xcore.plugin.social.presence;

import io.avaje.inject.PostConstruct;
import io.avaje.inject.PreDestroy;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.xcore.plugin.common.PLog;
import org.xcore.plugin.concurrent.ScheduledTasks;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.PlayerPresenceRepository;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.PlayerPids;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.startup.ShutdownOrder;
import org.xcore.protocol.generated.messages.identity.IdentityMessages.PlayerPresenceChangedV1;
import org.xcore.protocol.generated.messages.identity.PlayerPresenceChangedV1State;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletionStage;

/**
 * Who is online where. A player's presence is written twice:
 * <ul>
 *     <li>to Redis, which friends read: entries expire on their own when a server dies;</li>
 *     <li>to the {@code online*} fields of the players collection, which the Discord bot and
 *     the website read.</li>
 * </ul>
 * Coming online and moving between servers are announced with {@code player.presence.changed}
 * so friends can be told; a quick reconnect to the same server is not.
 */
@Singleton
@RequiredArgsConstructor
public class PresenceService {

    private static final float REFRESH_SECONDS = 30f;

    private final PresenceStore store;
    private final PlayerPresenceRepository flags;
    private final SessionService sessions;
    private final NetworkService network;
    private final TomlXcoreConfig config;
    private final ScheduledTasks tasks = new ScheduledTasks(PresenceService.class);

    @PostConstruct
    public void start() {
        tasks.every(REFRESH_SECONDS, REFRESH_SECONDS, this::refresh);
    }

    @PreDestroy(priority = ShutdownOrder.STOP_PRODUCERS)
    public void stop() {
        tasks.close();
    }

    /**
     * Clears the flags a previous process of this server left behind. Must run before the
     * first player joins.
     */
    public void clearStale() {
        flags.clearServerAsync(server())
                .thenAccept(cleared -> PLog.info("Cleared stale online flags of @: @", server(), cleared))
                .exceptionally(error -> {
                    PLog.warn("Failed to clear stale online flags: @", error);
                    return null;
                });
    }

    /** Records a player who joined this server. */
    public void joined(Session session) {
        PlayerData data = session.data;
        if (data == null || data.uuid == null || data.uuid.isBlank()) return;

        data.online = true;
        data.onlineSince = System.currentTimeMillis();
        data.onlineServer = server();
        flags.markOnlineAsync(data.uuid, server()).exceptionally(error -> {
            PLog.warn("Failed to mark player @ online: @", data.uuid, error);
            return false;
        });

        Presence presence = of(data);
        String name = session.player != null ? session.player.coloredName() : data.nickname;
        store.claim(presence).thenAccept(previous -> announce(presence, name, previous));
    }

    /** Records a player who left this server. */
    public void left(PlayerData data) {
        if (data == null || data.uuid == null || data.uuid.isBlank()) return;

        data.online = false;
        data.onlineSince = 0L;
        data.onlineServer = "";
        flags.markOfflineAsync(data.uuid, server()).exceptionally(error -> {
            PLog.warn("Failed to mark player @ offline: @", data.uuid, error);
            return false;
        });
        store.release(data.uuid, server());
    }

    /** Applies a changed visibility at once instead of at the next refresh. */
    public void visibilityChanged(Session session) {
        if (session.data == null || session.player == null) return;
        store.refresh(List.of(of(session.data)));
    }

    /** The players of {@code uuids} who are online and visible to their friends. */
    public CompletionStage<Map<String, Presence>> find(Collection<String> uuids) {
        return store.find(uuids).thenApply(found -> {
            var visible = new java.util.HashMap<String, Presence>();
            found.forEach((uuid, presence) -> {
                if (presence.visible()) visible.put(uuid, presence);
            });
            return visible;
        });
    }

    /** This server's name, as presence records it. */
    public String server() {
        return config.server.name;
    }

    void refresh() {
        List<Presence> local = new ArrayList<>();
        sessions.forEachOnline(session -> {
            if (session.data != null && session.data.uuid != null && !session.data.uuid.isBlank()) {
                local.add(of(session.data));
            }
        });
        store.refresh(local);
    }

    void announce(Presence presence, String name, String previous) {
        if (!presence.visible() || !PlayerPids.isAssigned(presence.pid()) || presence.pid() < 1) return;
        if (Objects.equals(previous, presence.server())) return;
        var state = previous == null ? PlayerPresenceChangedV1State.ONLINE : PlayerPresenceChangedV1State.MOVED;
        String shown = name == null || name.isBlank() ? "#" + presence.pid() : name;
        network.post(new PlayerPresenceChangedV1(presence.uuid(), presence.pid(), shown, presence.server(), state,
                previous, presence.showsServer()));
    }

    private Presence of(PlayerData data) {
        long since = data.onlineSince > 0 ? data.onlineSince : System.currentTimeMillis();
        return new Presence(data.uuid, data.pid, server(), since, Visibility.parse(data.friendVisibility));
    }
}
