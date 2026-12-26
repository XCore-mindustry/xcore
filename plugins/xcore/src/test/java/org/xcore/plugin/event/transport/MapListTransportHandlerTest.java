package org.xcore.plugin.event.transport;

import arc.func.Cons;
import arc.files.Fi;
import arc.struct.Seq;
import arc.struct.StringMap;
import mindustry.Vars;
import mindustry.game.Gamemode;
import mindustry.game.Rules;
import mindustry.maps.Maps;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.InlineStorageExecutor;
import org.xcore.plugin.concurrent.RealStorageExecutor;
import org.xcore.plugin.database.repository.MapDataRepository;
import org.xcore.plugin.database.repository.MapDataRepository.InstalledMap;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.service.network.RedisNetworkBackend;
import org.xcore.protocol.generated.messages.maps.MapsMessages.MapsListRequestV1;

import java.util.HashMap;
import java.util.List;
import java.util.Map;


import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class MapListTransportHandlerTest {

    private Maps originalMaps;
    private mindustry.core.GameState originalState;
    private Async async;
    private final org.xcore.plugin.service.map.MapCatalogService catalog = mock(org.xcore.plugin.service.map.MapCatalogService.class);

    private MapListTransportHandlerFixture fixture(NetworkService network, TomlXcoreConfig config,
                                                   MapDataRepository maps, Async async) {
        var fixture = new MapListTransportHandlerFixture();
        fixture.network = network;
        fixture.config = config;
        fixture.catalog = catalog;
        fixture.maps = maps;
        fixture.async = async;
        return fixture;
    }

    private MapListTransportHandler handler(NetworkService network, TomlXcoreConfig config,
                                            MapDataRepository maps, Async async) {
        return fixture(network, config, maps, async).build();
    }

    @BeforeEach
    void setUp() {
        originalMaps = Vars.maps;
        originalState = Vars.state;
        async = new Async(RealStorageExecutor.create(), Runnable::run);
    }

    @AfterEach
    void tearDown() {
        Vars.maps = originalMaps;
        Vars.state = originalState;
    }

    @Test
    @DisplayName("maps list request is ignored for other servers")
    void mapsListRequest_isIgnoredForOtherServers() {
        NetworkService network = mock(NetworkService.class);
        TomlXcoreConfig config = new TomlXcoreConfig();
        config.server.name = "mini-pvp";
        MapDataRepository mapDataRepository = mock(MapDataRepository.class);

        MapListTransportHandler handler = handler(network, config, mapDataRepository, async);

        Map<Class<?>, Cons<?>> listeners = new HashMap<>();
        captureListeners(network, listeners);

        handler.registerListeners();

        listener(listeners, MapsListRequestV1.class)
                .get(new MapsListRequestV1("other-server"));

        verifyNoInteractions(catalog);
        verifyNoInteractions(mapDataRepository);
        verify(network, never()).respond(any(), any());
    }

    @Test
    @DisplayName("maps list request is handled for same server")
    void mapsListRequest_isHandledForSameServer() {
        NetworkService network = mock(NetworkService.class);
        TomlXcoreConfig config = new TomlXcoreConfig();
        config.server.name = "mini-pvp";
        MapDataRepository mapDataRepository = mock(MapDataRepository.class);

        Maps maps = mock(Maps.class);
        Vars.maps = maps;
        when(maps.customMaps()).thenReturn(Seq.with());

        Vars.state = new mindustry.core.GameState();
        Vars.state.rules = mock(Rules.class);
        when(Vars.state.rules.mode()).thenReturn(Gamemode.pvp);

        MapListTransportHandler handler = handler(network, config, mapDataRepository,
                // The list path reads the engine on the game thread, queries Mongo on the
                // storage executor, then builds the response back on the game thread. Running
                // the executor inline is the only way to observe the end of that chain from
                // a test without sleeping.
                new Async(InlineStorageExecutor.create(), Runnable::run));

        Map<Class<?>, Cons<?>> listeners = new HashMap<>();
        captureListeners(network, listeners);

        handler.registerListeners();

        listener(listeners, MapsListRequestV1.class)
                .get(new MapsListRequestV1("mini-pvp"));

        verify(network).respond(any(), any());
    }

    @Test
    @DisplayName("a failed map lookup still answers the peer")
    void mapsListRequest_respondsEvenWhenTheRepositoryFails() {
        NetworkService network = mock(NetworkService.class);
        TomlXcoreConfig config = new TomlXcoreConfig();
        config.server.name = "mini-pvp";
        MapDataRepository mapDataRepository = mock(MapDataRepository.class);
        // thenMain completes exceptionally when the storage stage throws, and nothing
        // observes that future. Swallowing it would leave the peer waiting out its timeout
        // with no answer and nothing in the log.
        when(mapDataRepository.findInstalled(any(), anyString()))
                .thenThrow(new IllegalStateException("mongodb is unreachable"));

        Maps maps = mock(Maps.class);
        Vars.maps = maps;
        // A real map, not an empty list: with no maps the repository is never consulted, so
        // the test would pass whether or not the failure path works. Built into a local
        // first, because realMap stubs a mock and nesting that inside an unfinished when()
        // corrupts the stubbing.
        mindustry.maps.Map alpha = realMap("Alpha");
        when(maps.customMaps()).thenReturn(Seq.with(alpha));
        when(catalog.discordUploadFor(alpha)).thenReturn(new org.xcore.plugin.model.MapDiscordUpload("123", "Reviewer", 1, null, null));

        Vars.state = new mindustry.core.GameState();
        Vars.state.rules = mock(Rules.class);
        when(Vars.state.rules.mode()).thenReturn(Gamemode.pvp);

        MapListTransportHandler handler = handler(network, config, mapDataRepository, new Async(InlineStorageExecutor.create(), Runnable::run));

        Map<Class<?>, Cons<?>> listeners = new HashMap<>();
        captureListeners(network, listeners);
        handler.registerListeners();

        listener(listeners, MapsListRequestV1.class).get(new MapsListRequestV1("mini-pvp"));

        verify(mapDataRepository).findInstalled(any(), anyString());
        var response = ArgumentCaptor.forClass(org.xcore.protocol.generated.messages.maps.MapsMessages.MapsListResponseV1.class);
        verify(network).respond(any(), response.capture());
        assertThat(response.getValue().maps().getFirst().discordUpload().uploadedBy().discordId()).isEqualTo("123");
    }

    @Test
    @DisplayName("a failed lookup still lists every map")
    void mapsListRequest_listsEveryMapWhenTheLookupFails() {
        NetworkService network = mock(NetworkService.class);
        TomlXcoreConfig config = new TomlXcoreConfig();
        config.server.name = "mini-pvp";
        MapDataRepository mapDataRepository = mock(MapDataRepository.class);
        when(mapDataRepository.findInstalled(any(), anyString()))
                .thenThrow(new IllegalStateException("mongodb is unreachable"));

        mindustry.maps.Map first = realMap("Alpha");
        mindustry.maps.Map second = realMap("Beta");
        Maps maps = mock(Maps.class);
        Vars.maps = maps;
        Seq<mindustry.maps.Map> bothMaps = Seq.with(first, second);
        when(maps.customMaps()).thenReturn(bothMaps);

        Vars.state = new mindustry.core.GameState();
        Vars.state.rules = mock(Rules.class);
        when(Vars.state.rules.mode()).thenReturn(Gamemode.pvp);

        MapListTransportHandler handler = handler(network, config, mapDataRepository, new Async(InlineStorageExecutor.create(), Runnable::run));

        Map<Class<?>, Cons<?>> listeners = new HashMap<>();
        captureListeners(network, listeners);
        handler.registerListeners();

        listener(listeners, MapsListRequestV1.class).get(new MapsListRequestV1("mini-pvp"));

        ArgumentCaptor<Object> response = ArgumentCaptor.forClass(Object.class);
        verify(network).respond(any(), response.capture());
        // Both maps still appear, without metadata. A map with no persisted record already
        // serialises this way, so a failed lookup is the same answer a missing one gives.
        assertThat(response.getValue().toString()).contains("Alpha", "Beta");
    }

    @Test
    @DisplayName("the list shows the ratings of the whole map, not only this file and mode")
    void mapsListRequest_showsTheTotalsOfTheMap() {
        NetworkService network = mock(NetworkService.class);
        TomlXcoreConfig config = new TomlXcoreConfig();
        config.server.name = "mini-pvp";
        MapDataRepository mapDataRepository = mock(MapDataRepository.class);
        var own = new org.xcore.plugin.model.MapData("Alpha", "alpha.msav", "somebody", "pvp");
        own.like = 2;
        own.popularity = 4.5;
        when(mapDataRepository.findInstalled(List.of(new InstalledMap("alpha.msav", "Alpha", "somebody"),
                new InstalledMap("beta.msav", "Beta", "somebody")), "pvp"))
                .thenReturn(java.util.Arrays.asList(own, null));
        var entities = mock(org.xcore.plugin.service.map.MapEntities.class);
        when(entities.totals(List.of("alpha.msav", "beta.msav")))
                .thenReturn(Map.of("alpha.msav", new org.xcore.plugin.service.map.MapEntities.Totals(9, 1, 7)));

        Maps maps = mock(Maps.class);
        Vars.maps = maps;
        mindustry.maps.Map alpha = realMap("Alpha");
        mindustry.maps.Map beta = realMap("Beta");
        when(maps.customMaps()).thenReturn(Seq.with(alpha, beta));
        Vars.state = new mindustry.core.GameState();
        Vars.state.rules = mock(Rules.class);
        when(Vars.state.rules.mode()).thenReturn(Gamemode.pvp);

        var fixture = fixture(network, config, mapDataRepository, new Async(InlineStorageExecutor.create(), Runnable::run));
        fixture.entities = entities;
        MapListTransportHandler handler = fixture.build();
        Map<Class<?>, Cons<?>> listeners = new HashMap<>();
        captureListeners(network, listeners);
        handler.registerListeners();

        listener(listeners, MapsListRequestV1.class).get(new MapsListRequestV1("mini-pvp"));

        var response = ArgumentCaptor.forClass(org.xcore.protocol.generated.messages.maps.MapsMessages.MapsListResponseV1.class);
        verify(network).respond(any(), response.capture());
        var listed = response.getValue().maps();
        assertThat(listed.get(0).like()).isEqualTo(9);
        assertThat(listed.get(0).dislike()).isEqualTo(1);
        assertThat(listed.get(0).reputation()).isEqualTo(7);
        assertThat(listed.get(0).popularity()).isEqualTo(4.5);
        assertThat(listed.get(0).gameMode()).isEqualTo("pvp");
        // A file whose map is not known yet keeps what it had: here, no record at all.
        assertThat(listed.get(1).like()).isNull();
        assertThat(own.like).isEqualTo(2);
        // One lookup for the list, not one per map.
        verify(mapDataRepository).findInstalled(any(), anyString());
        verifyNoMoreInteractions(mapDataRepository);
    }

    /**
     * A real Map, not a mock: {@code file} is a final field, so Mockito cannot populate it
     * and the mapper would dereference null while reading the file name.
     */
    private static mindustry.maps.Map realMap(String name) {
        StringMap tags = new StringMap();
        tags.put("name", name);
        tags.put("author", "somebody");
        tags.put("description", "a test map");

        Fi file = mock(Fi.class);
        when(file.name()).thenReturn(name.toLowerCase(java.util.Locale.ROOT) + ".msav");
        // java.util.Map is imported in this file, so the constructor needs qualifying too.
        return new mindustry.maps.Map(file, 10, 10, tags, true);
    }

    private static void captureListeners(NetworkService network, Map<Class<?>, Cons<?>> listeners) {        doAnswer(invocation -> {
            listeners.put(invocation.getArgument(0), invocation.getArgument(1));
            return mock(RedisNetworkBackend.Subscription.class);
        }).when(network).subscribe(any(), any());
    }

    @SuppressWarnings("unchecked")
    private static <T> Cons<T> listener(Map<Class<?>, Cons<?>> listeners, Class<T> type) {
        return (Cons<T>) listeners.get(type);
    }
}
