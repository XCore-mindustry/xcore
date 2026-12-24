package org.xcore.plugin.event;

import arc.util.Log;
import io.avaje.inject.PostConstruct;
import io.avaje.inject.PreDestroy;
import jakarta.inject.Singleton;
import mindustry.core.Version;
import mindustry.game.EventType;
import mindustry.gen.Groups;
import mindustry.net.Administration;
import org.xcore.plugin.concurrent.ScheduledTasks;
import org.xcore.plugin.concurrent.StorageExecutor;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.event.transport.CasesTransportHandler;
import org.xcore.plugin.event.transport.ChatTransportHandler;
import org.xcore.plugin.event.transport.DiscordLinkTransportHandler;
import org.xcore.plugin.event.transport.MapImageTransportHandler;
import org.xcore.plugin.event.transport.MapInspectTransportHandler;
import org.xcore.plugin.event.transport.MapListTransportHandler;
import org.xcore.plugin.event.transport.MapTransportHandler;
import org.xcore.plugin.event.transport.ModerationTransportHandler;
import org.xcore.plugin.event.transport.RatingTransportHandler;
import org.xcore.plugin.event.transport.SecurityTransportHandler;
import org.xcore.plugin.event.transport.WarnsTransportHandler;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.startup.ShutdownOrder;
import org.xcore.protocol.generated.messages.server.ServerMessages.ServerActionV1;
import org.xcore.protocol.generated.messages.server.ServerMessages.ServerHeartbeatV1;

import java.time.Clock;
import java.util.List;

@Singleton
public class TransportService {

    private final List<Runnable> registrations;
    private final SecurityTransportHandler securityTransportHandler;
    private final NetworkService network;
    private final TomlXcoreConfig config;
    private final PublicHostResolver publicHost;
    private final EventSubscriptions subscriptions = new EventSubscriptions();
    private final Runnable reconnectHook = this::registerListeners;
    private final ScheduledTasks tasks = new ScheduledTasks(TransportService.class);
    private ScheduledTasks.Handle heartbeatTask;
    private volatile boolean stopped;

    public TransportService(ChatTransportHandler chatTransportHandler,
                            DiscordLinkTransportHandler discordLinkTransportHandler,
                            ModerationTransportHandler moderationTransportHandler,
                            MapTransportHandler mapTransportHandler,
                            MapListTransportHandler mapListTransportHandler,
                            MapInspectTransportHandler mapInspectTransportHandler,
                            RatingTransportHandler ratingTransportHandler,
                            SecurityTransportHandler securityTransportHandler,
                            NetworkService network,
                            TomlXcoreConfig config,
                            StorageExecutor storageExecutor,
                            CasesTransportHandler casesTransportHandler,
                            MapImageTransportHandler mapImageTransportHandler,
                            WarnsTransportHandler warnsTransportHandler,
                            Clock clock) {
        this.securityTransportHandler = securityTransportHandler;
        this.network = network;
        this.config = config;
        publicHost = new PublicHostResolver(config, storageExecutor, clock, PublicHostResolver::openConnection);
        registrations = List.of(
                chatTransportHandler::registerListeners,
                discordLinkTransportHandler::registerListeners,
                moderationTransportHandler::registerListeners,
                mapTransportHandler::registerListeners,
                mapListTransportHandler::registerListeners,
                mapInspectTransportHandler::registerListeners,
                ratingTransportHandler::registerListeners,
                securityTransportHandler::registerListeners,
                casesTransportHandler::registerListeners,
                mapImageTransportHandler::registerListeners,
                warnsTransportHandler::registerListeners
        );
    }

    @PostConstruct
    public void init() {
        network.registerReconnectHook(reconnectHook);
        registerListeners();

        subscriptions.on(EventType.ServerLoadEvent.class, event -> startHeartbeat());
    }

    private synchronized void startHeartbeat() {
        if (stopped) return;
        if (heartbeatTask != null) heartbeatTask.cancel();
        network.post(new ServerActionV1("Server loaded", config.server.name));
        securityTransportHandler.start();

        heartbeatTask = tasks.every(10f, 30f, () -> {
            try {
                String desc = Administration.Config.desc.string();
                if ("off".equalsIgnoreCase(desc) || desc == null) {
                    desc = "";
                }
                String mapName = mindustry.Vars.state.map != null ? mindustry.Vars.state.map.name() : "-";
                int wave = mindustry.Vars.state.wave;
                String modeName = mindustry.Vars.state.rules.modeName != null && !mindustry.Vars.state.rules.modeName.isEmpty()
                        ? mindustry.Vars.state.rules.modeName
                        : mindustry.Vars.state.rules.mode().name();
                int tps = (arc.Core.graphics != null ? arc.Core.graphics.getFramesPerSecond() : 60);

                network.post(new ServerHeartbeatV1(
                        config.server.name,
                        config.discord.channelIdAsLong(),
                        Groups.player.size(),
                        // A limit of 0 or less means no limit; say so with 0, as server discovery does.
                        config.server.playerLimit > 0 ? config.server.playerLimit + Groups.player.count(p -> p.admin) : 0,
                        Version.buildString(),
                        publicHost.resolveHostAddress(),
                        Administration.Config.port.num(),
                        desc,
                        mapName,
                        wave,
                        modeName,
                        tps
                ));
            } catch (Exception ex) {
                Log.err("Failed to publish heartbeat", ex);
            }
        });
    }

    @PreDestroy(priority = ShutdownOrder.STOP_PRODUCERS)
    public synchronized void stop() {
        stopped = true;
        subscriptions.close();
        network.unregisterReconnectHook(reconnectHook);
        tasks.close();
        heartbeatTask = null;
    }

    private void registerListeners() {
        if (stopped) return;
        registrations.forEach(Runnable::run);
    }
}
