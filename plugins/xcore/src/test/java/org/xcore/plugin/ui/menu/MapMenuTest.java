package org.xcore.plugin.ui;

import arc.files.Fi;
import arc.struct.Seq;
import arc.struct.StringMap;
import com.ospx.flubundle.Bundle;
import jakarta.inject.Provider;
import mindustry.core.GameState;
import mindustry.game.Gamemode;
import mindustry.gen.Player;
import mindustry.maps.Map;
import mindustry.net.NetConnection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.permission.RolesWorld;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.InlineStorageExecutor;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.database.repository.EventDataRepository;
import org.xcore.plugin.database.repository.MapDataRepository;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.model.MapData;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.service.MapService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.ui.MenuService;
import org.xcore.plugin.ui.MindustryMenuGateway;
import org.xcore.plugin.ui.menu.EventMenu;
import org.xcore.plugin.ui.menu.MapMenu;
import org.xcore.plugin.ui.menu.MapMenuFixture;
import org.xcore.plugin.ui.menu.event.EventBrowseView;
import org.xcore.plugin.ui.menu.event.EventEditorView;
import org.xcore.plugin.ui.menu.event.EventUiModel;
import org.xcore.plugin.service.EventEditorService;
import org.xcore.plugin.service.EventService;
import org.xcore.plugin.service.EventViewService;
import org.xcore.plugin.service.EventRotation;
import org.xcore.plugin.service.map.MapPreviewService;
import org.xcore.plugin.vote.VoteService;
import org.xcore.testkit.ui.UiWireMessage;

import java.time.Clock;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MapMenuTest {

    private SessionService sessionService;
    private MapDataRepository mapDataRepository;
    private final EventRotation rotation = mock(EventRotation.class);
    private EventDataRepository eventDataRepository;
    private MapService mapService;
    private MindustryMenuGateway gateway;
    private MenuService menuService;
    private MapMenu mapMenu;
    private Session session;
    private final org.xcore.plugin.service.map.MapCatalogService catalog = mock(org.xcore.plugin.service.map.MapCatalogService.class);
    private TomlSecretsConfig secretsConfig;
    private GameState originalState;

    private MapMenu menu(TomlXcoreConfig config, SessionService sessions, EventMenu eventMenu,
                         MenuService menus) {
        var fixture = new MapMenuFixture();
        fixture.config = config;
        fixture.secrets = secretsConfig;
        fixture.sessions = sessions;
        fixture.maps = mapDataRepository;
        fixture.mapService = mapService;
        fixture.catalog = catalog;
        fixture.eventMenu = eventMenu;
        fixture.menuService = menus;
        return fixture.build();
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        sessionService = mock(SessionService.class);
        mapDataRepository = mock(MapDataRepository.class);
        eventDataRepository = mock(EventDataRepository.class);
        mapService = mock(MapService.class);
        gateway = mock(MindustryMenuGateway.class);

        Provider<SessionService> sessionProvider = mock(Provider.class);
        when(sessionProvider.get()).thenReturn(sessionService);
        menuService = new MenuService(sessionProvider, gateway);

        TomlXcoreConfig config = new TomlXcoreConfig();
        config.normalize();
        secretsConfig = new TomlSecretsConfig();
        secretsConfig.pagination.mapsPerPage = 2;

        EventMenu eventMenu = mock(EventMenu.class);

        mapMenu = menu(config, sessionService, eventMenu, menuService);

        originalState = mindustry.Vars.state;
        mindustry.Vars.state = new GameState();
        mindustry.game.Rules rules = mock(mindustry.game.Rules.class);
        when(rules.mode()).thenReturn(Gamemode.pvp);
        mindustry.Vars.state.rules = rules;

        session = session();
        when(sessionService.get("viewer-1")).thenReturn(session);
    }

    @AfterEach
    void tearDown() {
        mindustry.Vars.state = originalState;
    }

    @Test
    void gameOverMenuNamesAndCreditsTheActualNextMap() {
        var next = new MapData("Another map", "next.msav", "Someone else", "pvp");
        var installed = createMap("Next");
        when(catalog.discordUploadFor(installed)).thenReturn(new org.xcore.plugin.model.MapDiscordUpload(
                "123", "Reviewer", 1, "234", "Creator", "reviewer", "creator"));
        when(sessionService.get(session.player.uuid())).thenReturn(session);
        var localization = session.locale();
        when(localization.format(anyString())).thenAnswer(call -> call.getArgument(0));
        var previousPlayers = mindustry.gen.Groups.player;
        mindustry.gen.Groups.player = new mindustry.entities.EntityGroup<>(Player.class, false, false);
        mindustry.gen.Groups.player.add(session.player);
        try {
            mapMenu.showGameOverMenu(null, next, mindustry.game.Team.sharded, installed);
            var content = org.mockito.ArgumentCaptor.forClass(String.class);
            verify(gateway).menu(eq(session.player), eq(0), anyString(), content.capture(), any());
            assertThat(content.getValue()).contains("map-vote-content", "map-upload-creator");
            verify(localization).t(eq("map-vote-content"), argThat((java.util.Map<String, Object> args) ->
                    "Next".equals(args.get("mapName")) && "author".equals(args.get("author"))));
        } finally { mindustry.gen.Groups.player = previousPlayers; }
    }

    @Test
    @DisplayName("on the event server a map offers an event of its own, which opens in the editor with that map")
    @SuppressWarnings("unchecked")
    void map_createStartAction_opensTheEventEditor() {
        TomlXcoreConfig eventConfig = new TomlXcoreConfig();
        eventConfig.server.name = "event";
        eventConfig.normalize();

        SessionService localSessionService = mock(SessionService.class);
        MindustryMenuGateway localGateway = mock(MindustryMenuGateway.class);
        Provider<SessionService> localSessionProvider = mock(Provider.class);
        when(localSessionProvider.get()).thenReturn(localSessionService);
        MenuService localMenuService = new MenuService(localSessionProvider, localGateway);

        Session eventSession = session(eventConfig, localMenuService);
        when(localSessionService.get("viewer-1")).thenReturn(eventSession);

        EventEditorService eventEditorService = new EventEditorService(eventDataRepository, mapDataRepository, rotation);
        EventViewService eventViewService = new EventViewService(eventDataRepository, mapDataRepository,
                mock(org.xcore.plugin.database.repository.PlayerDataRepository.class), rotation);

        Provider<MapMenu> localMapProvider = mock(Provider.class);
        EventMenu realEventMenu = new EventMenu(secretsConfig, localSessionService, mapService,
                mock(EventService.class), eventEditorService, eventViewService, mock(VoteService.class),
                localMapProvider, mock(MapPreviewService.class), localMenuService,
                new Async(InlineStorageExecutor.create(), Runnable::run), Clock.systemDefaultZone(),
                new EventBrowseView(Clock.systemDefaultZone()),
                new EventEditorView(Clock.systemDefaultZone(), secretsConfig));

        MapMenu eventMapMenu = menu(eventConfig, localSessionService, realEventMenu, localMenuService);
        when(localMapProvider.get()).thenReturn(eventMapMenu);

        MapData mapData = new MapData("Map1", "Map1.msav", "author", "pvp");
        mapData.id = new org.bson.types.ObjectId();
        when(mapDataRepository.findById(mapData.id)).thenReturn(mapData);
        when(mapService.findPersistedMap(any())).thenReturn(null);
        when(mapService.getAvailableMaps()).thenReturn(Seq.with());

        eventMapMenu.map("viewer-1", mapData);

        localMenuService.onMenuBuilderResult(eventSession,
                new UiWireMessage.Choose(localMenuService.getMenuBuilderId(), 0, "action:create_event").toMenuResult());

        assertThat(eventSession.hasHistory()).isFalse();
        assertThat(eventSession.activePrompt()).isNull();
        assertThat(eventSession.textHandler).isNull();
        // The map dialog, then the editor in its place.
        verify(localGateway, times(2)).menuBuilder(eq(eventSession.player), anyInt(), anyLong(), any(), eq(false),
                eq(true), eq(true), any());
        EventUiModel shown = (EventUiModel) eventSession.activeUiSession().model();
        assertThat(shown.view()).isEqualTo(EventUiModel.View.EDITOR);
        assertThat(shown.editing().draft().map()).isEqualTo(EventEditorService.MapChoice.of(mapData));
        verify(localGateway, never()).textInput(any(), anyInt(), anyString(), anyString(), anyInt(), anyString(),
                anyBoolean());
    }

    @Test
    @DisplayName("maps empty sends empty message and does not render menu")
    void maps_empty_sendsEmptyMessage() {
        when(mapService.getAvailableMaps()).thenReturn(Seq.with());

        mapMenu.maps("viewer-1", 1);

        assertThat(session.activeScreen()).isNull();
        verify(gateway, never()).menu(any(), anyInt(), anyString(), anyString(), any());
    }

    private Map createMap(String name) {
        return new Map(
                new Fi(name + ".msav"),
                100,
                100,
                StringMap.of("name", name, "author", "author"),
                true
        );
    }

    private Session session() {
        return session(new TomlXcoreConfig(), menuService);
    }

    private Session session(TomlXcoreConfig config, MenuService menuService) {
        Player player = Player.create();
        player.con = mock(NetConnection.class);
        PlayerData data = new PlayerData("viewer-1", true);
        data.uuid = "viewer-1";
        Session session = new Session(
                secretsConfig,
                mock(Bundle.class),
                menuService,
                mock(org.xcore.plugin.database.repository.PlayerDataRepository.class),
                player,
                data
        );
        session.permissions = RolesWorld.permissionsFor(session);
        Localization localization = mock(Localization.class);
        when(localization.t(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        when(localization.t(anyString(), anyMap())).thenAnswer(invocation -> invocation.getArgument(0));
        when(localization.getLocale()).thenReturn(Locale.US);
        session.localization = localization;
        return session;
    }
}
