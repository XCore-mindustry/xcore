package tilelogger;

import arc.Events;
import com.ospx.flubundle.Bundle;
import com.ospx.flubundle.mindustry.Messenger;
import mindustry.content.UnitTypes;
import mindustry.game.EventType;
import mindustry.game.Team;
import mindustry.net.Administration.PlayerInfo;
import mindustry.world.Tile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.xcore.testkit.fixtures.HeadlessWorld;
import org.xcore.testkit.fixtures.MockPlayer;
import org.xcore.testkit.fixtures.junit.HeadlessWorldExtension;
import org.xcore.testkit.fixtures.junit.WithHeadlessWorld;
import tilelogger.event.TileLoggerEventHandler;
import tilelogger.service.TileLoggerService;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith({HeadlessWorldExtension.class, MockitoExtension.class})
@WithHeadlessWorld(width = 32, height = 32)
class TileLoggerEventHandlerTest {
    @Mock private TileLoggerService service;

    private TileLoggerEventHandler handler;
    private final org.xcore.plugin.integration.rollback.PlayerRollbackRegistry rollbacks =
            new org.xcore.plugin.integration.rollback.PlayerRollbackRegistry();

    @BeforeEach
    void setUp() {
        handler = new TileLoggerEventHandler(service, Messenger.of(Bundle.INSTANCE), rollbacks);
        handler.init();
    }

    @AfterEach
    void stop() {
        handler.stop();
    }

    @Test
    @DisplayName("init registers BlockBuildEndEvent: calls logBuild for non-breaking player builds")
    void onBlockBuildEndEventCallsLogBuild(HeadlessWorld world) {
        MockPlayer player = world.addPlayer("Builder", Team.sharded);
        player.spawnUnit(UnitTypes.dagger);
        Tile tile = world.tile(4, 4);
        PlayerInfo info = player.player().getInfo();

        when(service.unitToPlayerInfo(player.unit())).thenReturn(info);

        Events.fire(new EventType.BlockBuildEndEvent(tile, player.unit(), Team.sharded, false, null));

        verify(service).logBuild(tile, info, ActionKind.BUILD_COMPLETED);

        // Verify breaking builds are ignored
        clearInvocations(service);
        Events.fire(new EventType.BlockBuildEndEvent(tile, player.unit(), Team.sharded, true, null));
        verify(service, never()).logBuild(any(), any(), any());
        verify(service).logDestroy(tile, info, ActionKind.DESTROY_COMPLETED);
    }

    @Test
    @DisplayName("BlockBuildBeginEvent: logs started rather than completed destruction")
    void onBlockBuildBeginEventCallsLogDestroy(HeadlessWorld world) {
        MockPlayer player = world.addPlayer("Breaker", Team.sharded);
        player.spawnUnit(UnitTypes.dagger);
        Tile tile = world.tile(6, 6);
        PlayerInfo info = player.player().getInfo();

        when(service.unitToPlayerInfo(player.unit())).thenReturn(info);

        Events.fire(new EventType.BlockBuildBeginEvent(tile, Team.sharded, player.unit(), true));

        verify(service).logBuild(tile, info, ActionKind.DESTROY_STARTED);

        // Verify non-breaking build start does not log destroy
        clearInvocations(service);
        Events.fire(new EventType.BlockBuildBeginEvent(tile, Team.sharded, player.unit(), false));
        verify(service, never()).logDestroy(any(), any(), any());
        verify(service).logBuild(tile, info, ActionKind.BUILD_STARTED);
    }

    @Test
    @DisplayName("TapEvent: calls sendTileHistory when player has inspect mode enabled in PlayerConfig")
    void onTapEventCallsSendTileHistoryWhenInspectModeEnabled(HeadlessWorld world) {
        MockPlayer player = world.addPlayer("Inspector", Team.sharded);
        Tile tile = world.tile(12, 14);

        PlayerConfig config = new PlayerConfig();
        config.historySize = 6;

        when(service.getPlayerConfig(player.player())).thenReturn(config);
        when(service.useAdminTools(player.player())).thenReturn(true);

        Events.fire(new EventType.TapEvent(player.player(), tile));

        short expectedX = (short) tile.centerX();
        short expectedY = (short) tile.centerY();
        verify(service).sendTileHistory(expectedX, expectedY, player.player());
        verify(service).showHistory(player.player(), expectedX, expectedY, 6);

        // When tile is null, no history is requested
        clearInvocations(service);
        Events.fire(new EventType.TapEvent(player.player(), null));
        verify(service, never()).sendTileHistory(anyInt(), anyInt(), any());
    }

    @Test
    @DisplayName("A ban rolls the target back by UUID over the whole map, only for a native admin")
    void banRollbackUsesTheBannedUuidAndTheAdminRight(HeadlessWorld world) {
        var admin = world.addPlayer("Admin", Team.sharded).player();
        when(service.rollback(eq(admin), any(PlayerDescriptor.class), eq(-1), eq(0L), any(Rect.class))).thenReturn(3);

        admin.admin = false;
        org.assertj.core.api.Assertions.assertThat(rollbacks.rollback(admin, "target-uuid", "482", 482)).isNegative();
        verify(service, never()).rollback(any(), any(PlayerDescriptor.class), anyInt(), anyLong(), any(Rect.class));

        admin.admin = true;
        org.assertj.core.api.Assertions.assertThat(rollbacks.rollback(admin, "target-uuid", "482", 482)).isEqualTo(3);
        var target = org.mockito.ArgumentCaptor.forClass(PlayerDescriptor.class);
        var area = org.mockito.ArgumentCaptor.forClass(Rect.class);
        verify(service).rollback(eq(admin), target.capture(), eq(-1), eq(0L), area.capture());
        org.assertj.core.api.Assertions.assertThat(target.getValue().uuid).isEqualTo("target-uuid");
        org.assertj.core.api.Assertions.assertThat(target.getValue().id).isEqualTo(482);
        org.assertj.core.api.Assertions.assertThat(new int[]{area.getValue().x1, area.getValue().y1,
                area.getValue().x2, area.getValue().y2}).containsExactly(0, 0, 31, 31);

        handler.stop();
        org.assertj.core.api.Assertions.assertThat(rollbacks.available()).isFalse();
    }
}
