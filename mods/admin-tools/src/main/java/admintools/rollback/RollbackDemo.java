package admintools.rollback;

import admintools.client.ClientSession;
import admintools.client.ui.PanelHost;
import admintools.ui.window.WindowManager;
import arc.Core;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.core.GameState;
import mindustry.game.Team;
import mindustry.world.Tile;
import org.xcore.protocol.packet.rollback.RollbackPackets.Kind;
import org.xcore.protocol.packet.rollback.RollbackPackets.Result;

/** Isolated layout fixture for DevHarness, excluded from the release jar. */
public final class RollbackDemo {
    private RollbackDemo() {}

    public static void show(WindowManager manager, boolean preview) {
        if (!Vars.state.isMenu() || Vars.net.active()) return;
        var window = manager.getWindow("rollback");
        if (preview) map();
        // Offline, so the demo's requests go nowhere.
        var offline = new ClientSession("demo", () -> false, (name, data) -> {}, Runnable::run, () -> 0);
        var session = new RollbackSession(offline, id -> Vars.content.blocks().get(id).size, () -> {});
        session.reset("demo");
        session.draft("482", 3);
        session.pick();
        session.tap(42, 35);
        session.tap(56, 45);
        if (preview) {
            session.preview();
            var result = new Result();
            result.session = "demo";
            result.id = 1;
            result.token = "demo";
            result.name = "Quasar";
            result.status = "preview";
            result.rows = new int[]{
                    48, 40, 0, Blocks.router.id, 0, Kind.RESTORE.ordinal(),
                    49, 40, 0, Blocks.conveyor.id, 0, Kind.RESTORE.ordinal(),
                    50, 40, Blocks.router.id, 0, 0, Kind.REMOVE.ordinal(),
                    51, 40, Blocks.sorter.id, Blocks.sorter.id, 0, Kind.CONFIGURE.ordinal(),
                    48, 44, 0, Blocks.copperWall.id, 0, Kind.RESTORE.ordinal(),
                    49, 44, 0, Blocks.copperWall.id, 0, Kind.RESTORE.ordinal(),
                    50, 44, 0, Blocks.copperWall.id, 0, Kind.RESTORE.ordinal(),
                    52, 40, Blocks.conveyor.id, Blocks.router.id, 0, Kind.REPLACE.ordinal(),
                    45, 40, Blocks.coreShard.id, 0, 0, Kind.PROTECTED.ordinal()};
            session.receive(result);
            session.tap(49, 40);
        }
        window.getContent().clear();
        var panel = new PanelHost<>(window.getContent(), window::hide, size -> new RollbackPanel(size, p -> {}), session.view());
        if (preview) manager.underlay(new RollbackOverlay(session, window::isOpen,
                () -> panel.post(() -> new RollbackPanel.Refresh(session.view()))));
        window.show();
        window.setCollapsed(false);
        window.resizeTo(390f, 600f);
        window.moveTo(32f, 60f);
    }

    private static void map() {
        Vars.world.loadGenerator(96, 80, tiles -> {
            tiles.each((x, y) -> tiles.set(x, y, new Tile(x, y, Blocks.stone, Blocks.air, Blocks.air)));
            tiles.get(45, 40).setBlock(Blocks.coreShard, Team.sharded);
            for (int x = 47; x <= 61; x++)
                if (x != 48 && x != 49) tiles.get(x, 40).setBlock(
                        x == 50 ? Blocks.router : x == 51 ? Blocks.sorter : Blocks.conveyor, Team.sharded, 2);
            for (int x = 43; x <= 55; x++) {
                if (x < 48 || x > 50) tiles.get(x, 44).setBlock(Blocks.copperWall, Team.sharded);
                tiles.get(x, 36).setBlock(Blocks.copperWall, Team.sharded);
            }
        });
        Vars.state.set(GameState.State.paused);
        Vars.player.set(43 * Vars.tilesize, 40 * Vars.tilesize);
        Core.camera.position.set(Vars.player);
        Vars.renderer.setScale(5f);
    }
}
