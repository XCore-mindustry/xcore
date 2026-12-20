package tilelogger;

import com.ospx.flubundle.Bundle;
import mindustry.content.Blocks;
import mindustry.core.NetServer;
import mindustry.game.Team;
import mindustry.gen.ClientPacketReliableCallPacket;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.StorageExecutor;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.PlayerPids;
import org.xcore.plugin.permission.PermissionNodes;
import org.xcore.plugin.service.FindService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.testkit.fixtures.HeadlessWorld;
import org.xcore.testkit.fixtures.MockPlayer;
import org.xcore.testkit.fixtures.junit.HeadlessWorldExtension;
import org.xcore.testkit.fixtures.junit.WithHeadlessWorld;
import tilelogger.service.TileLoggerService;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.xcore.protocol.packet.rollback.RollbackPackets.*;

@ExtendWith(HeadlessWorldExtension.class)
@WithHeadlessWorld(width = 32, height = 32)
class RollbackEndpointTest {
    private final PlayerDataRepository repository = mock(PlayerDataRepository.class);
    private final Session session = mock(Session.class);
    private final PlayerData target = new PlayerData();
    private MockPlayer admin;
    private TileLoggerService service;
    private long serial;

    @BeforeEach void setup(HeadlessWorld world) {
        var sessions = mock(SessionService.class);
        var async = new Async(mock(StorageExecutor.class), Runnable::run);
        service = new TileLoggerService(repository, sessions, mock(FindService.class), Bundle.INSTANCE, async);
        service.resetHistory("", true);
        service.registerPackets();
        admin = world.addPlayer("Moderator", Team.sharded);
        session.player = admin.player();
        session.player.admin = true;
        var data = new PlayerData();
        data.adminModVersion = "2.3";
        when(session.getData()).thenReturn(data);
        when(sessions.get(admin.uuid())).thenReturn(session);
        when(session.has(PermissionNodes.MINDUSTRY_ADMIN)).thenReturn(true);
        target.pid = 482;
        target.uuid = "builder";
        target.nickname = "[green]Quasar";
        when(repository.findByPidAsync(482)).thenReturn(CompletableFuture.completedFuture(target));
        for (int x : new int[]{4, 6}) {
            world.setBlock(x, 4, Blocks.router, Team.sharded);
            TileLogger.record(x, 4, target.uuid, Team.sharded.id, Blocks.router.id, 0,
                    ConfigCodec.encode(null), ActionKind.BUILD_COMPLETED);
        }
    }

    @AfterEach void stop() { service.unregisterPackets(); }

    private List<Result> results() {
        return admin.sentPackets(ClientPacketReliableCallPacket.class).stream()
                .filter(packet -> RESULT.equals(packet.type))
                .map(packet -> HistoryWire.read(Result.class, packet.contents)).toList();
    }

    private Result last() {
        var replies = results();
        var result = replies.get(replies.size() - 1);
        assertThat(result.id).isEqualTo(serial);
        return result;
    }

    private void request() {
        var preview = new Preview();
        preview.session = TileLogger.sessionId();
        preview.id = ++serial;
        preview.pid = target.pid;
        preview.x1 = preview.y1 = 1;
        preview.x2 = preview.y2 = 12;
        preview.minutes = 3;
        NetServer.serverPacketReliable(admin.player(), PREVIEW, HistoryWire.write(preview));
    }

    private void apply(Result preview, String mask) {
        var confirm = new Apply();
        confirm.session = preview.session;
        confirm.token = preview.token;
        confirm.mask = mask;
        confirm.id = ++serial;
        NetServer.serverPacketReliable(admin.player(), APPLY, HistoryWire.write(confirm));
    }

    @Test void previewIsReadOnlyAndOnlySelectedRowsCanBeCommittedOnce(HeadlessWorld world) {
        NetServer.serverPacketReliable(admin.player(), HELLO, TileLogger.sessionId());
        assertThat(admin.sentPackets(ClientPacketReliableCallPacket.class)).anyMatch(
                p -> READY.equals(p.type) && TileLogger.sessionId().equals(p.contents));
        long before = TileLogger.currentState(4, 4).sequence;
        request();
        var preview = last();
        assertThat(preview.status).isEqualTo("preview");
        assertThat(preview.name).isEqualTo("Quasar");
        assertThat(preview.rows).hasSize(2 * STRIDE);
        assertThat(preview.rows[5]).isEqualTo(Kind.REMOVE.ordinal());
        assertThat(TileLogger.currentState(4, 4).sequence).isEqualTo(before);
        assertThat(world.tile(4, 4).block()).isSameAs(Blocks.router);
        world.setBlock(20, 4, Blocks.router, Team.sharded);
        TileLogger.record(20, 4, target.uuid, Team.sharded.id, Blocks.router.id, 0,
                ConfigCodec.encode(null), ActionKind.BUILD_COMPLETED);
        apply(preview, "10");
        assertThat(last().status).isEqualTo("done");
        assertThat(last().applied).isEqualTo(1);
        assertThat(world.tile(preview.rows[0], 4).block()).isSameAs(Blocks.air);
        assertThat(world.tile(preview.rows[STRIDE], 4).block()).isSameAs(Blocks.router);
        apply(preview, "01");
        assertThat(last().status).isEqualTo("stale");
        assertThat(world.tile(preview.rows[STRIDE], 4).block()).isSameAs(Blocks.router);
    }

    @Test void zeroAndNegativePidsCanBePreviewedButAMissingPidCannot() {
        for (int pid : new int[]{0, -12}) {
            service.resetHistory("", true); // skips the half-second limit between previews
            target.pid = pid;
            when(repository.findByPidAsync(pid)).thenReturn(CompletableFuture.completedFuture(target));
            request();
            assertThat(last().status).isEqualTo("preview");
        }
        target.pid = new Preview().pid;
        request();
        assertThat(last().status).isEqualTo("invalid");
    }

    @Test void unknownPidIsNotPrintedAsANumber() {
        assertThat(new PlayerDescriptor("Fake #482", "x", PlayerPids.NONE)).hasToString("Fake #482 [gray]#[white]?");
        assertThat(new PlayerDescriptor("Event", "x", -1)).hasToString("Event [gray]#[white]-1");
    }

    @Test void restoresDemolishedBuildingAndRotationWithoutRemovingUnselectedBlocks(HeadlessWorld world) {
        var config = ConfigCodec.encode(null);
        TileLogger.record(5, 6, "other", Team.sharded.id, Blocks.copperWall.id, 0, config, ActionKind.BUILD_COMPLETED);
        TileLogger.record(5, 6, target.uuid, Team.sharded.id, Blocks.copperWall.id, 0, config, ActionKind.DESTROY_COMPLETED);
        world.setBlock(8, 6, Blocks.conveyor, Team.sharded);
        TileLogger.record(8, 6, "other", Team.sharded.id, Blocks.conveyor.id, 1, config, ActionKind.BUILD_COMPLETED);
        TileLogger.record(8, 6, target.uuid, Team.sharded.id, Blocks.conveyor.id, 0, config, ActionKind.ROTATE);
        request();
        var preview = last();
        var mask = new StringBuilder();
        for (int i = 0; i < preview.rows.length; i += STRIDE) {
            var kind = Kind.values()[preview.rows[i + 5]];
            mask.append(kind == Kind.RESTORE || kind == Kind.CONFIGURE ? '1' : '0');
        }
        apply(preview, mask.toString());
        assertThat(last().applied).isEqualTo(2);
        assertThat(world.tile(5, 6).block()).isSameAs(Blocks.copperWall);
        assertThat(world.tile(8, 6).build.rotation).isEqualTo(1);
        assertThat(world.tile(4, 4).block()).isSameAs(Blocks.router);
        assertThat(TileLogger.currentState(5, 6).uuid).isEqualTo("other");
    }

    @Test void replacementIsDistinctFromRestoringAnEmptyTile(HeadlessWorld world) {
        TileLogger.record(5, 7, "other", Team.sharded.id, Blocks.copperWall.id, 0,
                ConfigCodec.encode(null), ActionKind.BUILD_COMPLETED);
        world.setBlock(5, 7, Blocks.router, Team.sharded);
        TileLogger.record(5, 7, target.uuid, Team.sharded.id, Blocks.router.id, 0,
                ConfigCodec.encode(null), ActionKind.BUILD_COMPLETED);
        request();
        var preview = last();
        var mask = new StringBuilder();
        for (int i = 0; i < preview.rows.length; i += STRIDE)
            mask.append(preview.rows[i + 5] == Kind.REPLACE.ordinal() ? '1' : '0');
        apply(preview, mask.toString());
        assertThat(last().applied).isEqualTo(1);
        assertThat(world.tile(5, 7).block()).isSameAs(Blocks.copperWall);
        assertThat(world.tile(4, 4).block()).isSameAs(Blocks.router);
    }

    @Test void invalidMaskCannotBeRetried(HeadlessWorld world) {
        request();
        var preview = last();
        apply(preview, "1x");
        assertThat(last().status).isEqualTo("stale");
        apply(preview, "11");
        assertThat(last().status).isEqualTo("stale");
        assertThat(world.tile(4, 4).block()).isSameAs(Blocks.router);
    }

    @Test void changedWorldRejectsEntireSelectionBeforeFirstWrite(HeadlessWorld world) {
        request();
        var preview = last();
        world.setBlock(preview.rows[STRIDE], 4, Blocks.sorter, Team.sharded);
        apply(preview, "11");
        assertThat(last().status).isEqualTo("stale");
        assertThat(world.tile(preview.rows[0], 4).block()).isSameAs(Blocks.router);
    }

    @Test void sameLookingBlockWithNewSequenceInvalidatesThePreview(HeadlessWorld world) {
        request();
        var preview = last();
        TileLogger.record(6, 4, target.uuid, Team.sharded.id, Blocks.router.id, 0,
                ConfigCodec.encode(null), ActionKind.BUILD_COMPLETED);
        apply(preview, "11");
        assertThat(last().status).isEqualTo("stale");
        assertThat(world.tile(4, 4).block()).isSameAs(Blocks.router);
    }

    @Test void cannotSelectProtectedRowsEvenWithForgedMask(HeadlessWorld world) {
        world.setBlock(9, 9, Blocks.coreShard, Team.sharded);
        TileLogger.record(9, 9, target.uuid, Team.sharded.id, Blocks.coreShard.id, 0,
                ConfigCodec.encode(null), ActionKind.BUILD_COMPLETED);
        request();
        var preview = last();
        assertThat(preview.rows).hasSize(3 * STRIDE);
        assertThat(List.of(preview.rows[5], preview.rows[11], preview.rows[17])).contains(Kind.PROTECTED.ordinal());
        apply(preview, "111");
        assertThat(last().status).isEqualTo("stale");
        assertThat(world.tile(4, 4).block()).isSameAs(Blocks.router);
        assertThat(world.tile(9, 9).block()).isSameAs(Blocks.coreShard);
    }

    @Test void mapResetInvalidatesConfirmation(HeadlessWorld world) {
        request();
        var preview = last();
        service.resetHistory("", true);
        apply(preview, "11");
        assertThat(last().status).isEqualTo("stale");
        assertThat(world.tile(4, 4).block()).isSameAs(Blocks.router);
    }

    @Test void losingPermissionDuringLookupDropsResponse() {
        var future = new CompletableFuture<PlayerData>();
        when(repository.findByPidAsync(482)).thenReturn(future);
        request();
        when(session.has(PermissionNodes.MINDUSTRY_ADMIN)).thenReturn(false);
        future.complete(target);
        assertThat(results()).isEmpty();
    }

    @Test void revokedAdminCannotCommitOrReuseTokenAfterReinstatement(HeadlessWorld world) {
        request();
        var preview = last();
        admin.player().admin = false;
        apply(preview, "11");
        admin.player().admin = true;
        apply(preview, "11");
        assertThat(last().status).isEqualTo("stale");
        assertThat(world.tile(4, 4).block()).isSameAs(Blocks.router);
    }
}
