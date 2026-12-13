package org.xcore.plugin.command.controller.server;

import com.google.gson.Gson;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.InlineStorageExecutor;
import org.xcore.plugin.config.SerializationFactory;
import org.xcore.plugin.config.ServerLocalConfigPathEditor;
import org.xcore.plugin.config.ServerLocalConfigTomlRenderer;
import org.xcore.plugin.config.ServerLocalConfigTomlStore;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.service.FindService;
import org.xcore.plugin.service.TopMenuCacheService;

import static org.mockito.Mockito.mock;

/**
 * Builds a {@link DataController} with a real config, path editor and renderer and mocks for
 * storage. A test replaces only the fields it cares about.
 */
public final class DataControllerFixture {
    public PlayerDataRepository repository = mock(PlayerDataRepository.class);
    public TomlXcoreConfig config = new TomlXcoreConfig();
    public Gson gson = new SerializationFactory().prettyGson();
    public FindService find = mock(FindService.class);
    public TopMenuCacheService topMenuCache = mock(TopMenuCacheService.class);
    public ServerLocalConfigPathEditor pathEditor = new ServerLocalConfigPathEditor(gson);
    public ServerLocalConfigTomlRenderer tomlRenderer = new ServerLocalConfigTomlRenderer();
    public ServerLocalConfigTomlStore tomlStore = mock(ServerLocalConfigTomlStore.class);
    public Async async = new Async(InlineStorageExecutor.create(), Runnable::run);

    public DataController build() {
        return new DataController(repository, config, gson, find, topMenuCache, pathEditor, tomlRenderer, tomlStore, async);
    }
}
