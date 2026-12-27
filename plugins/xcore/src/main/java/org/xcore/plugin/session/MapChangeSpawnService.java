package org.xcore.plugin.session;

import io.avaje.inject.PostConstruct;
import io.avaje.inject.PreDestroy;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import mindustry.game.EventType;
import mindustry.gen.Player;
import org.xcore.plugin.event.EventSubscriptions;
import org.xcore.plugin.startup.ShutdownOrder;

/**
 * Gives players a unit as soon as they have loaded the next map.
 *
 * <p>Mindustry does this only for a player who joins. After a map change the same connection
 * confirms again, {@code NetServer.connectConfirm} returns early, and the player waits out
 * {@code Player.deathDelay} first: a second, which does not even start while the game is paused.
 */
@Singleton
@RequiredArgsConstructor
public class MapChangeSpawnService {
    private final EventSubscriptions subscriptions = new EventSubscriptions();

    private final ObserverService observerService;

    @PostConstruct
    public void init() {
        subscriptions.on(EventType.PlayerConnectionConfirmed.class, event -> onConnectionConfirmed(event.player));
    }

    private void onConnectionConfirmed(Player player) {
        // A joining player is not connected yet: Mindustry spawns them itself, after PlayerJoin.
        if (player.con == null || !player.con.hasConnected) return;
        // A /sync confirms again too, and usually finds the unit alive. The reload has reset the
        // team of a spectator, which ObserverService restores only on the next update.
        if (!player.dead() || observerService.isObserving(player)) return;
        player.checkSpawn();
    }

    @PreDestroy(priority = ShutdownOrder.STOP_PRODUCERS)
    public void shutdownEventSubscriptions() {
        subscriptions.close();
    }
}
