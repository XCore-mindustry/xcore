package admintools.ban;

import admintools.ban.BanModel.Draft;
import admintools.ban.BanModel.Target;
import admintools.client.ClientSession;
import admintools.client.ui.LocalGateway;
import admintools.client.ui.LocalModal;
import arc.Core;
import arc.scene.ui.CheckBox;
import arc.scene.ui.TextField;
import mindustry.Vars;

import java.util.function.Function;

/** Owns all pending targets on one connection. Only one modal can request a sanction at a time. */
public final class BanManager implements ClientSession.Part {
    private final BanQueue queue = new BanQueue();
    private final BanTransport transport;
    private LocalModal<BanModel, BanController.Event> active;

    public BanManager(BanTransport transport) {
        this.transport = transport;
    }

    public void receive(String json) {
        if (!transport.connected().getAsBoolean()) return;
        Target target;
        try {
            target = BanTransport.decode(json);
        } catch (RuntimeException invalid) {
            Vars.ui.showErrorMessage(Core.bundle.get("admintools.ban.parse_error"));
            return;
        }
        Target first = queue.offer(target);
        if (first != null) open(first);
    }

    private void open(Target target) {
        Function<String, String> reason = id -> Core.bundle.get("admintools.ban.reason." + id);
        var controller = new BanController(transport, reason, LocalModal::screen);
        var initial = BanModel.open(target, reason.apply("1"), transport.offersRollback());
        active = new LocalModal<>(controller, initial, BanController.Cancel.INSTANCE, () -> {
            active = null;
            Target next = queue.finish(target);
            if (next != null) open(next);
        });
        active.gateway().onBuild(BanManager::bind);
        active.show();
    }

    private static void bind(LocalGateway<BanModel, BanController.Event> gateway) {
        var reason = (TextField) gateway.find("ban.reason");
        var duration = (TextField) gateway.find("ban.duration");
        var rollback = (CheckBox) gateway.find("ban.rollback");
        Runnable edit = () -> gateway.session().dispatch(new BanController.Edit(
                new Draft(reason.getText(), duration.getText(), rollback != null && rollback.isChecked())));
        reason.changed(edit);
        duration.changed(edit);
        if (rollback != null) rollback.changed(edit);
    }

    @Override
    public void reset(boolean server) {
        queue.clear();
        if (active != null) active.gateway().detach();
    }
}
