package org.xcore.plugin.command.controller.client;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.cloud.XCoreSender;
import org.xcore.plugin.database.repository.MapDataRepository;
import org.xcore.plugin.service.MapService;
import org.xcore.plugin.service.map.MapReputationService;
import org.xcore.plugin.ui.menu.MapMenu;
import org.xcore.plugin.vote.SkipVoteService;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class MapControllerVoteNewWaveTest {

    @Test
    @DisplayName("vnw delegates to the skip vote service non-forced path")
    void vnwDelegatesToService() {
        SkipVoteService skipVotes = mock(SkipVoteService.class);
        MapController controller = new MapController(
                mock(MapDataRepository.class),
                mock(MapService.class),
                skipVotes,
                mock(MapReputationService.class),
                mock(MapMenu.class),
                async()
        );

        XCoreSender sender = mock(XCoreSender.class);
        var player = mock(mindustry.gen.Player.class);
        org.mockito.Mockito.when(sender.player()).thenReturn(player);

        controller.vnw(sender);

        verify(skipVotes).startNewWaveSession(player, false);
    }

    @Test
    @DisplayName("avnw delegates to the skip vote service forced path")
    void avnwDelegatesToService() {
        SkipVoteService skipVotes = mock(SkipVoteService.class);
        MapController controller = new MapController(
                mock(MapDataRepository.class),
                mock(MapService.class),
                skipVotes,
                mock(MapReputationService.class),
                mock(MapMenu.class),
                async()
        );

        XCoreSender sender = mock(XCoreSender.class);
        var player = mock(mindustry.gen.Player.class);
        org.mockito.Mockito.when(sender.player()).thenReturn(player);

        controller.avnw(sender);

        verify(skipVotes).startNewWaveSession(player, true);
    }

    /** Not exercised by these cases, but the constructor requires one. */
    private static org.xcore.plugin.concurrent.Async async() {
        return new org.xcore.plugin.concurrent.Async(
                org.xcore.plugin.concurrent.RealStorageExecutor.create(), Runnable::run);
    }
}
