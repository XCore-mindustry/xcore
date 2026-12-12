package org.xcore.plugin.command.controller.server;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.xcore.plugin.cloud.XCoreSender;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.InlineStorageExecutor;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.service.FindService;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.service.PlayerDisplayService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionFixture;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.ui.MenuService;
import org.xcore.protocol.generated.messages.identity.IdentityMessages.PlayerBadgeInventoryChangedCommandV1;

import java.util.HashSet;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class BadgeAdminControllerTest {

    @Test
    @DisplayName("badge grant publishes inventory change with structured server name")
    void grant_publishesInventoryChangeWithStructuredServerName() {
        TomlXcoreConfig config = new TomlXcoreConfig();
        config.server.name = "mini-pvp";

        PlayerDataRepository playerDataRepository = mock(PlayerDataRepository.class);
        Session session = session("uuid-1", "Tester");
        SessionService sessionService = mock(SessionService.class);
        when(sessionService.getAllCachedSnapshot()).thenReturn(List.of(session));
        when(sessionService.get("uuid-1")).thenReturn(session);

        NetworkService network = mock(NetworkService.class);
        PlayerDisplayService playerDisplayService = mock(PlayerDisplayService.class);
        BadgeAdminController controller = new BadgeAdminController(
                sessionService,
                mock(FindService.class),
                network,
                playerDisplayService,
                playerDataRepository,
                config,
                new Async(InlineStorageExecutor.create(), Runnable::run)
        );

        when(playerDataRepository.addUnlockedBadgeAsync("uuid-1", "translator")).thenReturn(CompletableFuture.completedFuture(true));
        controller.grant(mock(XCoreSender.class), "uuid-1", "translator");

        ArgumentCaptor<PlayerBadgeInventoryChangedCommandV1> eventCaptor = ArgumentCaptor.forClass(PlayerBadgeInventoryChangedCommandV1.class);
        verify(network).post(eventCaptor.capture());
        verify(playerDisplayService).refresh(session);

        assertThat(eventCaptor.getValue().playerUuid()).isEqualTo("uuid-1");
        assertThat(eventCaptor.getValue().activeBadge()).isEmpty();
        assertThat(eventCaptor.getValue().unlockedBadges()).containsExactly("translator");
        assertThat(eventCaptor.getValue().server()).isEqualTo("mini-pvp");
    }

    @Test
    @DisplayName("badge grant to an offline player looks them up asynchronously and persists the change")
    void grant_toOfflinePlayer_resolvesAsynchronously() {
        PlayerDataRepository playerDataRepository = mock(PlayerDataRepository.class);
        SessionService sessionService = mock(SessionService.class);
        when(sessionService.getAllCachedSnapshot()).thenReturn(List.of());
        FindService find = mock(FindService.class);
        PlayerData offline = new PlayerData();
        offline.uuid = "uuid-2";
        offline.nickname = "Away";
        when(find.resolvePlayerDataAsync("#2")).thenReturn(CompletableFuture.completedFuture(offline));
        NetworkService network = mock(NetworkService.class);
        BadgeAdminController controller = new BadgeAdminController(sessionService, find, network,
                mock(PlayerDisplayService.class), playerDataRepository, new TomlXcoreConfig(),
                new Async(InlineStorageExecutor.create(), Runnable::run));

        when(playerDataRepository.addUnlockedBadgeAsync("uuid-2", "translator")).thenReturn(CompletableFuture.completedFuture(true));
        controller.grant(mock(XCoreSender.class), "#2", "translator");

        verify(network).post(org.mockito.ArgumentMatchers.any(PlayerBadgeInventoryChangedCommandV1.class));
        assertThat(offline.unlockedBadges).containsExactly("translator");
    }

    @Test
    @DisplayName("a badge change that was not saved is neither shown nor announced to other servers")
    void failedWrite_changesNothing() {
        PlayerDataRepository players = mock(PlayerDataRepository.class);
        Session session = session("uuid-1", "Tester");
        session.data.unlockedBadges.add("translator");
        session.data.activeBadge = "translator";
        SessionService sessions = mock(SessionService.class);
        when(sessions.getAllCachedSnapshot()).thenReturn(List.of(session));
        when(sessions.get("uuid-1")).thenReturn(session);
        NetworkService network = mock(NetworkService.class);
        var controller = new BadgeAdminController(sessions, mock(FindService.class), network,
                mock(PlayerDisplayService.class), players, new TomlXcoreConfig(),
                new Async(InlineStorageExecutor.create(), Runnable::run));
        when(players.setActiveBadgeAsync("uuid-1", "")).thenReturn(CompletableFuture.completedFuture(true));
        when(players.removeUnlockedBadgeAsync("uuid-1", "translator"))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("offline")))
                .thenReturn(CompletableFuture.completedFuture(true));

        controller.revoke(mock(XCoreSender.class), "uuid-1", "translator");
        verifyNoInteractions(network);
        assertThat(session.data.unlockedBadges).containsExactly("translator");

        controller.revoke(mock(XCoreSender.class), "uuid-1", "translator");
        verify(network).post(org.mockito.ArgumentMatchers.any(PlayerBadgeInventoryChangedCommandV1.class));
        assertThat(session.data.unlockedBadges).isEmpty();
        assertThat(session.data.activeBadge).isEmpty();
    }

    private Session session(String uuid, String nickname) {
        mindustry.gen.Player player = mock(mindustry.gen.Player.class);
        when(player.uuid()).thenReturn(uuid);

        PlayerData data = new PlayerData();
        data.uuid = uuid;
        data.nickname = nickname;
        data.unlockedBadges = new HashSet<>();
        data.activeBadge = "";

        return SessionFixture.create(player, data, mock(MenuService.class));
    }
}
