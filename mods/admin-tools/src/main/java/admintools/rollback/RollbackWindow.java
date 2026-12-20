package admintools.rollback;

import admintools.client.ui.PanelHost;
import admintools.history.HistoryTransport;
import admintools.history.HistoryWire;
import admintools.ui.components.ToastManager;
import admintools.ui.window.FloatingWindow;
import admintools.ui.window.WindowManager;
import admintools.ui.window.WindowSpec;
import arc.Core;
import arc.Events;
import arc.util.Time;
import mindustry.Vars;
import mindustry.game.EventType;
import mindustry.gen.Call;
import mindustry.gen.Icon;
import org.xcore.ui.kit.Accent;
import org.xcore.ui.kit.TextWidth;

import java.util.Objects;

import static admintools.rollback.RollbackPanel.t;
import static org.xcore.protocol.packet.rollback.RollbackPackets.*;

public final class RollbackWindow {
    private final RollbackSession session = new RollbackSession(
            (key, packet) -> Call.serverPacketReliable(key, HistoryWire.write(packet)), Time::millis,
            id -> Vars.content.blocks().get(id).size);
    private final FloatingWindow window;
    private final WindowManager manager;
    private final PanelHost<RollbackSession.View, RollbackPanel.Event> panel;
    private String world;
    private boolean supported, enabled, wasVisible, folded, offered;
    private Runnable listener = () -> {};

    public RollbackWindow(WindowManager manager, HistoryTransport history) {
        this.manager = manager;
        window = manager.createWindow(WindowSpec.of("rollback", t("title"), Icon.undo, Accent.GOLD, 390f, 600f),
                win -> {});
        panel = new PanelHost<>(window.getContent(), window::hide, size -> new RollbackPanel(size, this::press), session.view());
        window.parent.addChildAt(0, new RollbackOverlay(session, this::active, this::tapped));
        Vars.netClient.addPacketHandler(READY, id -> {
            if (id != null && id.equals(world)) supported = true;
        });
        Vars.netClient.addPacketHandler(RESULT, this::receive);
        Events.run(EventType.Trigger.update, () -> update(history.sessionId()));
        Events.on(EventType.WorldLoadBeginEvent.class, e -> reset());
        Events.on(EventType.ClientServerConnectEvent.class, e -> reset());
        Events.on(EventType.ResetEvent.class, e -> reset());
    }

    public boolean available() { return enabled && !session.busy(); }

    /** Runs when {@link #available()} changes. */
    public void observe(Runnable listener) { this.listener = listener; }

    public void open(int pid) {
        if (!enabled || session.busy()) return;
        session.reset(world);
        session.draft(String.valueOf(pid), 3);
        window.show();
        if (window.isCollapsed()) window.toggleCollapse();
        refresh();
    }

    private boolean active() {
        return enabled && window.visible && !manager.isHideAll() && Vars.state.isGame();
    }

    private void reset() {
        world = null;
        enabled = supported = folded = false;
        session.reset(null);
        if (window.visible) window.hide();
        refresh();
    }

    private void update(String id) {
        if (!Objects.equals(id, world)) {
            reset();
            world = id;
            if (id != null && Vars.net.client()) Call.serverPacketReliable(HELLO, id);
        }
        boolean allowed = supported && Vars.net.client() && Vars.player != null && Vars.player.admin;
        if (enabled != allowed) {
            enabled = allowed;
            session.reset(allowed ? world : null);
            if (!enabled && window.visible) window.hide();
            refresh();
        }
        if (wasVisible && !window.visible && !session.applying()) {
            folded = false;
            session.reset(enabled ? world : null);
            refresh();
        }
        wasVisible = window.visible;
        if (session.tick()) refresh();
    }

    private void receive(String data) {
        if (!enabled || data == null || data.length() > MAX_BYTES) return;
        Result result;
        try {
            result = HistoryWire.read(Result.class, data);
        } catch (RuntimeException invalid) {
            return;
        }
        if (session.receive(result)) refresh();
    }

    private void refresh() {
        panel.post(() -> new RollbackPanel.Refresh(session.view()));
        if (offered == available()) return;
        offered = !offered;
        listener.run();
    }

    private void tapped() {
        if (session.picking()) ToastManager.info(t("second"));
        else if (folded && window.isCollapsed()) window.toggleCollapse();
        if (!session.picking()) folded = false;
        refresh();
    }

    private void press(RollbackPanel.Press press) {
        if (!active() || session.busy()) return;
        if (press.minutes() > 0) session.draft(press.pid(), press.minutes());
        switch (press.action()) {
            case "pick" -> {
                session.pick();
                Core.scene.setKeyboardFocus(null);
                folded = Vars.mobile && !window.isCollapsed();
                if (folded) window.toggleCollapse();
                ToastManager.info(t("first"));
            }
            case "show" -> session.preview();
            case "edit" -> {
                folded = false;
                session.edit();
            }
            case "repair" -> session.keepBuildings();
            case "before" -> session.compare(true);
            case "after" -> session.compare(false);
            case "apply" -> {
                confirm();
                return;
            }
            default -> {
                if (press.action().startsWith("kind.")) session.toggle(Kind.valueOf(press.action().substring(5)));
            }
        }
        refresh();
    }

    private void confirm() {
        var view = session.view();
        var choice = view.selection();
        if (choice == null || view.compare() || choice.selectedCount() == 0) return;
        String target = TextWidth.escape(view.name()) + " #" + view.pid().replace("#", "");
        String message = t("confirm", target, choice.selectedCount(), view.area().size());
        Vars.ui.showConfirm(t("title"), message,
                () -> !active() || session.view().selection() != choice,
                () -> {
                    if (!active() || !Vars.player.admin) return;
                    session.apply(choice);
                    refresh();
                });
    }
}
