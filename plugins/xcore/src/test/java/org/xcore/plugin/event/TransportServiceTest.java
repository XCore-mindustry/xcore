package org.xcore.plugin.event;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.concurrent.StorageExecutor;
import org.xcore.plugin.event.transport.CasesTransportHandler;
import org.xcore.plugin.event.transport.ChatTransportHandler;
import org.xcore.plugin.event.transport.DiscordLinkTransportHandler;
import org.xcore.plugin.event.transport.MapImageTransportHandler;
import org.xcore.plugin.event.transport.MapInspectTransportHandler;
import org.xcore.plugin.event.transport.MapListTransportHandler;
import org.xcore.plugin.event.transport.MapTransportHandler;
import org.xcore.plugin.event.transport.RatingTransportHandler;
import org.xcore.plugin.event.transport.ModerationTransportHandler;
import org.xcore.plugin.event.transport.SecurityTransportHandler;
import org.xcore.plugin.event.transport.WarnsTransportHandler;
import org.xcore.plugin.permission.RolesWorld;
import org.xcore.plugin.service.NetworkService;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class TransportServiceTest {

    @Test
    void registersAllMapHandlersAtStartupAndAfterReconnect() {
        var maps = mock(MapTransportHandler.class);
        var list = mock(MapListTransportHandler.class);
        var inspect = mock(MapInspectTransportHandler.class);
        var network = mock(NetworkService.class);
        var service = new TransportService(
                mock(ChatTransportHandler.class), mock(DiscordLinkTransportHandler.class),
                mock(ModerationTransportHandler.class), maps, list, inspect,
                mock(RatingTransportHandler.class), mock(SecurityTransportHandler.class),
                network, new TomlXcoreConfig(), mock(StorageExecutor.class),
                mock(CasesTransportHandler.class), mock(MapImageTransportHandler.class),
                mock(WarnsTransportHandler.class), new RolesWorld.MutableClock()
        );

        try {
            service.init();
            verify(maps).registerListeners();
            verify(list).registerListeners();
            verify(inspect).registerListeners();

            var hook = ArgumentCaptor.forClass(Runnable.class);
            verify(network).registerReconnectHook(hook.capture());
            hook.getValue().run();

            verify(maps, times(2)).registerListeners();
            verify(list, times(2)).registerListeners();
            verify(inspect, times(2)).registerListeners();
        } finally {
            service.stop();
        }
    }
}
