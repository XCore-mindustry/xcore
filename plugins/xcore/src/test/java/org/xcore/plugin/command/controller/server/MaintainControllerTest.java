package org.xcore.plugin.command.controller.server;

import org.xcore.plugin.session.ObserverService;
import arc.files.Fi;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.xcore.plugin.cloud.XCoreSender;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.config.ServerLocalConfigTomlStore;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.event.handler.GameLifecycleHandler;
import org.xcore.protocol.generated.messages.server.ServerMessages.PlayerDataCacheReloadCommandV1;
import org.xcore.protocol.generated.messages.server.ServerMessages.ServerCommandExecuteCommandV1;
import org.xcore.plugin.service.FindService;
import org.xcore.plugin.service.MapIdentityAuditService;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.service.TopMenuCacheService;
import org.xcore.plugin.common.PluginState;

import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MaintainControllerTest {

    @Test
    @DisplayName("gcmd parses comma-separated targets from flag value")
    void gcmdParsesCommaSeparatedTargets() {
        var network = mock(NetworkService.class);
        var serverLocalConfig = new TomlXcoreConfig();
        var configFile = mock(Fi.class);
        var sender = mock(XCoreSender.class);

        var controller = createController(network, serverLocalConfig, configFile);
        controller.gcmd(sender, "say hello world", "mini-pvp,mini-hexed", false);

        var captor = ArgumentCaptor.forClass(ServerCommandExecuteCommandV1.class);
        verify(network).post(captor.capture());

        var event = captor.getValue();
        assertThat(event.command()).isEqualTo("say hello world");
        assertThat(event.targetServers()).containsExactly("mini-pvp", "mini-hexed");
        assertThat(event.exclusion()).isFalse();
        assertThat(event.sourceServer()).isEqualTo(serverLocalConfig.server.name);
    }

    @Test
    @DisplayName("gcmd sends command to all servers when targets are omitted")
    void gcmdFallsBackToAllServers() {
        var network = mock(NetworkService.class);
        var serverLocalConfig = new TomlXcoreConfig();
        var configFile = mock(Fi.class);
        var sender = mock(XCoreSender.class);

        var controller = createController(network, serverLocalConfig, configFile);
        controller.gcmd(sender, "say hello world", null, false);

        var captor = ArgumentCaptor.forClass(ServerCommandExecuteCommandV1.class);
        verify(network).post(captor.capture());

        var event = captor.getValue();
        assertThat(event.command()).isEqualTo("say hello world");
        assertThat(event.targetServers()).isEmpty();
        assertThat(event.exclusion()).isFalse();
    }

    @Test
    @DisplayName("gcmd preserves exclusion mode with parsed targets")
    void gcmdPreservesExclusionMode() {
        var network = mock(NetworkService.class);
        var serverLocalConfig = new TomlXcoreConfig();
        var configFile = mock(Fi.class);
        var sender = mock(XCoreSender.class);

        var controller = createController(network, serverLocalConfig, configFile);
        controller.gcmd(sender, "say hello world", "mini-pvp,mini-hexed", true);

        var captor = ArgumentCaptor.forClass(ServerCommandExecuteCommandV1.class);
        verify(network).post(captor.capture());

        var event = captor.getValue();
        assertThat(event.command()).isEqualTo("say hello world");
        assertThat(event.targetServers()).containsExactly("mini-pvp", "mini-hexed");
        assertThat(event.exclusion()).isTrue();
    }

    @Test
    @DisplayName("disable-cmd normalizes command and persists config")
    void disableCmd_normalizesCommandAndPersistsConfig() {
        var network = mock(NetworkService.class);
        var serverLocalConfig = new TomlXcoreConfig();
        var configFile = mock(Fi.class);
        var sender = mock(XCoreSender.class);

        var controller = createController(network, serverLocalConfig, configFile);
        controller.disableCmd(sender, " /Help   Me ");

        assertThat(serverLocalConfig.runtime.disabledCommands).containsExactly("help me");
        verify(configFile).writeString(anyString());
    }

    @Test
    @DisplayName("disable-cmd does not persist protected commands")
    void disableCmd_doesNotPersistProtectedCommands() {
        var network = mock(NetworkService.class);
        var serverLocalConfig = new TomlXcoreConfig();
        var configFile = mock(Fi.class);
        var sender = mock(XCoreSender.class);

        var controller = createController(network, serverLocalConfig, configFile);
        controller.disableCmd(sender, "disable-cmd nested");

        assertThat(serverLocalConfig.runtime.disabledCommands).isEmpty();
        verify(configFile, never()).writeString(anyString());
    }

    @Test
    @DisplayName("enable-feature removes disabled feature and persists config")
    void enableFeature_removesDisabledFeatureAndPersistsConfig() {
        var network = mock(NetworkService.class);
        var serverLocalConfig = new TomlXcoreConfig();
        serverLocalConfig.runtime.disabledFeatures.add("rtv");
        var configFile = mock(Fi.class);
        var sender = mock(XCoreSender.class);

        var controller = createController(network, serverLocalConfig, configFile);
        controller.enableFeature(sender, "rtv");

        assertThat(serverLocalConfig.runtime.disabledFeatures).doesNotContain("rtv");
        verify(configFile).writeString(anyString());
    }

    @Test
    @DisplayName("deleteBots invalidates top cache when players are removed")
    void deleteBots_invalidatesTopCacheWhenPlayersAreRemoved() {
        var network = mock(NetworkService.class);
        var repository = mock(PlayerDataRepository.class);
        var pluginState = new PluginState();
        var auditService = mock(MapIdentityAuditService.class);
        var topMenuCacheService = mock(TopMenuCacheService.class);
        var serverLocalConfig = new TomlXcoreConfig();
        serverLocalConfig.server.name = "alpha";
        var configFile = mock(Fi.class);
        var tomlStore = new ServerLocalConfigTomlStore(configFile);
        var sender = mock(XCoreSender.class);
        var async = mock(Async.class);
        doAnswer(invocation -> {
            invocation.<Runnable>getArgument(0).run();
            return null;
        }).when(async).run(any());

        when(repository.deleteBotsAsync()).thenReturn(CompletableFuture.completedFuture(3L));

        var controller = new MaintainController(
                network,
                repository,
                pluginState,
                mock(FindService.class),
                auditService,
                topMenuCacheService,
                serverLocalConfig,
                tomlStore,
                async,
                mock(GameLifecycleHandler.class),
                mock(ObserverService.class)
        );

        controller.deleteBots(sender);

        verify(repository).deleteBotsAsync();
        verify(topMenuCacheService).invalidateAllAsync();
        var captor = ArgumentCaptor.forClass(PlayerDataCacheReloadCommandV1.class);
        verify(network).post(captor.capture());
        assertThat(captor.getValue().server()).isEqualTo("alpha");
    }

    @Test
    @DisplayName("transport-reload does not wait for Redis on the game thread")
    void transportReloadRunsInTheBackground() {
        var network = mock(NetworkService.class);
        var async = mock(Async.class);
        var controller = createController(network, new TomlXcoreConfig(), mock(Fi.class), async);

        controller.transportReload(mock(XCoreSender.class));
        controller.redisReload(mock(XCoreSender.class));

        verify(network, never()).reloadBackend();
        var reload = ArgumentCaptor.forClass(Runnable.class);
        verify(async, times(2)).run(reload.capture());
        reload.getValue().run();
        verify(network).reloadBackend();
    }

    private static MaintainController createController(NetworkService network, TomlXcoreConfig serverLocalConfig, Fi configFile) {
        return createController(network, serverLocalConfig, configFile, mock(Async.class));
    }

    private static MaintainController createController(NetworkService network, TomlXcoreConfig serverLocalConfig, Fi configFile, Async async) {
        return new MaintainController(
                network,
                mock(PlayerDataRepository.class),
                new PluginState(),
                mock(FindService.class),
                mock(MapIdentityAuditService.class),
                mock(TopMenuCacheService.class),
                serverLocalConfig,
                new ServerLocalConfigTomlStore(configFile),
                async,
                mock(GameLifecycleHandler.class),
                mock(ObserverService.class)
        );
    }
}
