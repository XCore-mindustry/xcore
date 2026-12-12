package org.xcore.plugin.command.controller.server;

import com.google.gson.Gson;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.xcore.plugin.cloud.XCoreSender;
import org.xcore.plugin.config.ServerLocalConfigPathEditor;
import org.xcore.plugin.config.ServerLocalConfigTomlRenderer;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.model.PlayerData;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DataControllerTest {

    @Test
    @DisplayName("xconfigEdit updates in-memory config and persists through TOML store")
    void xconfigEdit_updatesConfigAndPersistsThroughTomlStore() {
        var fx = new DataControllerFixture();
        var sender = mock(XCoreSender.class);

        var controller = fx.build();
        controller.xconfigEdit(sender, "server.player_limit", "64");

        var configCaptor = ArgumentCaptor.forClass(TomlXcoreConfig.class);
        verify(fx.tomlStore).write(configCaptor.capture());
        assertThat(configCaptor.getValue().server.playerLimit).isEqualTo(64);
        assertThat(fx.config.server.playerLimit).isEqualTo(64);
    }

    @Test
    @DisplayName("xconfigEdit supports nested TOML-style paths")
    void xconfigEdit_supportsNestedTomlPaths() {
        var fx = new DataControllerFixture();
        var sender = mock(XCoreSender.class);

        var controller = fx.build();
        controller.xconfigEdit(sender, "transport.redis.url", "redis://example:6379");

        var configCaptor = ArgumentCaptor.forClass(TomlXcoreConfig.class);
        verify(fx.tomlStore).write(configCaptor.capture());
        assertThat(configCaptor.getValue().transport.redis.url).isEqualTo("redis://example:6379");
        assertThat(fx.config.transport.redis.url).isEqualTo("redis://example:6379");
    }

    @Test
    @DisplayName("xconfigEdit supports comma-separated translation pipeline updates")
    void xconfigEdit_supportsCommaSeparatedTranslationPipeline() {
        var fx = new DataControllerFixture();
        var sender = mock(XCoreSender.class);

        var controller = fx.build();
        controller.xconfigEdit(sender, "translation.pipeline", "google, openai, deepl");

        var configCaptor = ArgumentCaptor.forClass(TomlXcoreConfig.class);
        verify(fx.tomlStore).write(configCaptor.capture());
        assertThat(configCaptor.getValue().translation.pipeline)
                .containsExactly("google", "openai", "deepl");
        assertThat(fx.config.translation.pipeline)
                .containsExactly("google", "openai", "deepl");
    }

    @Test
    @DisplayName("xconfigEdit supports array-style translation pipeline updates")
    void xconfigEdit_supportsJsonArrayTranslationPipeline() {
        var fx = new DataControllerFixture();
        var sender = mock(XCoreSender.class);

        var controller = fx.build();
        controller.xconfigEdit(sender, "translation.pipeline", "[\"google\", \"openai\"]");

        var configCaptor = ArgumentCaptor.forClass(TomlXcoreConfig.class);
        verify(fx.tomlStore).write(configCaptor.capture());
        assertThat(configCaptor.getValue().translation.pipeline)
                .containsExactly("google", "openai");
        assertThat(fx.config.translation.pipeline)
                .containsExactly("google", "openai");
    }

    @Test
    @DisplayName("xconfigEdit does not persist when field is missing")
    void xconfigEdit_doesNotPersistWhenFieldIsMissing() {
        var fx = new DataControllerFixture();
        var sender = mock(XCoreSender.class);

        var controller = fx.build();
        controller.xconfigEdit(sender, "missing_field", "value");

        verify(fx.tomlStore, never()).write(any(TomlXcoreConfig.class));
        assertThat(fx.config.server.playerLimit).isEqualTo(30);
    }

    @Test
    @DisplayName("xconfigEdit does not persist when integer value is invalid")
    void xconfigEdit_doesNotPersistWhenIntegerValueIsInvalid() {
        var fx = new DataControllerFixture();
        var sender = mock(XCoreSender.class);

        var controller = fx.build();
        controller.xconfigEdit(sender, "server.player_limit", "not-a-number");

        verify(fx.tomlStore, never()).write(any(TomlXcoreConfig.class));
        assertThat(fx.config.server.playerLimit).isEqualTo(30);
    }

    @Test
    @DisplayName("xconfigEdit does not persist when boolean value is invalid")
    void xconfigEdit_doesNotPersistWhenBooleanValueIsInvalid() {
        var fx = new DataControllerFixture();
        var sender = mock(XCoreSender.class);

        var controller = fx.build();
        controller.xconfigEdit(sender, "gameStartedTimer", "maybe");

        verify(fx.tomlStore, never()).write(any(TomlXcoreConfig.class));
        assertThat(fx.config.server.gameStartedTimer).isTrue();
    }

    @Test
    @DisplayName("xconfigEdit does not persist when translation pipeline array is malformed")
    void xconfigEdit_doesNotPersistWhenTranslationPipelineArrayIsMalformed() {
        var fx = new DataControllerFixture();
        var sender = mock(XCoreSender.class);


        var controller = fx.build();
        controller.xconfigEdit(sender, "translation.pipeline", "[\"google\",");

        verify(fx.tomlStore, never()).write(any(TomlXcoreConfig.class));
        assertThat(fx.config.translation.pipeline).containsExactly("google");
    }

    @Test
    @DisplayName("xconfigEdit rejects dedicated disabled command paths")
    void xconfigEdit_rejectsDedicatedDisabledCommandPaths() {
        var fx = new DataControllerFixture();
        var sender = mock(XCoreSender.class);
        fx.pathEditor = mock(ServerLocalConfigPathEditor.class);

        var controller = fx.build();
        controller.xconfigEdit(sender, "runtime.disabled_commands", "[\"help\"]");

        verify(fx.tomlStore, never()).write(any(TomlXcoreConfig.class));
        verify(fx.pathEditor, never()).update(any(TomlXcoreConfig.class), any(String.class), any(String.class));
        assertThat(fx.config.runtime.disabledCommands).isEmpty();
    }

    @Test
    @DisplayName("xconfigEdit rejects dedicated disabled feature paths")
    void xconfigEdit_rejectsDedicatedDisabledFeaturePaths() {
        var fx = new DataControllerFixture();
        var sender = mock(XCoreSender.class);
        fx.pathEditor = mock(ServerLocalConfigPathEditor.class);

        var controller = fx.build();
        controller.xconfigEdit(sender, "disabledFeatures", "[\"rtv\"]");

        verify(fx.tomlStore, never()).write(any(TomlXcoreConfig.class));
        verify(fx.pathEditor, never()).update(any(TomlXcoreConfig.class), any(String.class), any(String.class));
        assertThat(fx.config.runtime.disabledFeatures).isEmpty();
    }

    @Test
    @DisplayName("editData preserves player _id when saving updated payload")
    void editDataPreservesMongoId() {
        var fx = new DataControllerFixture();
        fx.gson = new Gson();
        var sender = mock(XCoreSender.class);
        fx.pathEditor = mock(ServerLocalConfigPathEditor.class);

        var player = new PlayerData("u-1", true);
        player.pid = 0;
        player.nickname = "pizduk";
        player.hexedPoints = 123;
        player.id = new ObjectId();

        when(fx.find.playerDataAsync("#0")).thenReturn(java.util.concurrent.CompletableFuture.completedFuture(player));
        when(fx.repository.saveAsync(org.mockito.ArgumentMatchers.any(PlayerData.class))).thenReturn(java.util.concurrent.CompletableFuture.completedFuture(true));

        var controller = fx.build();
        controller.editData(sender, "#0", "hexedPoints", "0");

        var captor = ArgumentCaptor.forClass(PlayerData.class);
        verify(fx.repository).saveAsync(captor.capture());

        var saved = captor.getValue();
        assertThat(saved.id).isEqualTo(player.id);
        assertThat(saved.hexedPoints).isEqualTo(0);
        assertThat(saved.uuid).isEqualTo("u-1");
        verify(fx.topMenuCache).invalidateAllAsync();
    }

    @Test
    @DisplayName("xconfigShow renders TOML-shaped server-local config")
    void xconfigShow_rendersTomlShapedServerLocalConfig() {
        var fx = new DataControllerFixture();
        fx.config.server.name = "alpha";
        fx.config.server.playerLimit = 64;
        fx.config.transport.redis.url = "redis://example:6379";
        var sender = mock(XCoreSender.class);
        fx.tomlRenderer = mock(ServerLocalConfigTomlRenderer.class);
        when(fx.tomlRenderer.render(fx.config)).thenReturn("""
                version = 1

                [server]
                name = \"alpha\"
                player_limit = 64

                [transport.redis]
                url = \"redis://example:6379\"
                """);

        var controller = fx.build();
        controller.xconfigShow(sender);

        verify(fx.tomlRenderer).render(fx.config);
        verify(fx.tomlStore, never()).write(any(TomlXcoreConfig.class));
    }
}
