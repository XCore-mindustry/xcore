package org.xcore.plugin.startup;

import arc.net.Server;
import arc.util.Log;
import arc.util.Reflect;
import arc.util.Strings;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import mindustry.Vars;
import mindustry.gen.AdminRequestCallPacket;
import mindustry.net.ArcNetProvider;
import org.xcore.plugin.event.net.admin.AdminRequestHandler;
import org.xcore.plugin.event.net.chat.ChatMessageHandler;
import org.xcore.plugin.security.ingress.ConnectScreening;
import org.xcore.plugin.service.ServerDiscoveryService;

import java.io.IOException;
import java.nio.ByteBuffer;

import static mindustry.Vars.netServer;

@Singleton
public class RuntimeHookRegistrar {

    private final ChatMessageHandler chatMessageHandler;
    private final AdminRequestHandler adminRequestHandler;
    private final ServerDiscoveryService discoveryService;
    private final ConnectScreening connectScreening;

    @Inject
    public RuntimeHookRegistrar(ChatMessageHandler chatMessageHandler, AdminRequestHandler adminRequestHandler,
                                ServerDiscoveryService discoveryService, ConnectScreening connectScreening) {
        this.chatMessageHandler = chatMessageHandler;
        this.adminRequestHandler = adminRequestHandler;
        this.discoveryService = discoveryService;
        this.connectScreening = connectScreening;
    }

    public void register() {
        ArcNetProvider provider = Reflect.get(Vars.net, "provider");
        Server server = Reflect.get(provider, "server");

        server.setDiscoveryHandler((_, handler) -> {
            ByteBuffer buffer = ByteBuffer.allocate(500);
            // The handler runs on a UDP thread. Discovery answers from a snapshot that the
            // service keeps refreshed on the game thread, so a query flood cannot turn this
            // endpoint into a way to flood the tick loop. See ServerDiscoveryService.
            discoveryService.handleDiscovery(buffer, () -> {
                try {
                    handler.respond(buffer);
                } catch (IOException ex) {
                    Log.err("[Discovery] Failed to send server list response: @", Strings.getSimpleMessage(ex));
                }
            });
        });

        netServer.admins.addChatFilter(chatMessageHandler::handle);
        connectScreening.install();
        Vars.net.handleServer(AdminRequestCallPacket.class, adminRequestHandler::handle);
    }
}
