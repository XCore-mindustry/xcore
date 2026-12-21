package admintools;

import admintools.auth.AuthManager;
import admintools.auth.AuthNetwork;
import admintools.auth.AuthWindow;
import admintools.ban.BanManager;
import admintools.ban.BanTransport;
import admintools.client.ClientSession;
import admintools.client.Servers;
import admintools.client.Updater;
import admintools.client.input.ChatGuard;
import admintools.history.HistoryNetwork;
import admintools.input.FreeCamController;
import admintools.ui.components.ToastManager;
import admintools.ui.window.FloatingWindow;
import arc.Core;
import arc.Events;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import arc.util.Log;
import arc.util.Reflect;
import mindustry.Vars;
import mindustry.game.EventType;
import mindustry.gen.Call;
import mindustry.gen.Icon;
import mindustry.mod.Mod;
import org.xcore.ui.kit.Kit;

public class AdminTools extends Mod {
    @Override
    public void init() {
        String version = Vars.mods.getMod(AdminTools.class).meta.version;
        var connection = new ClientSession(version, Vars.net::client, Call::serverPacketReliable, Core.app::post);
        var auth = new AuthManager(connection, Core.settings, System::currentTimeMillis,
                () -> Vars.player != null && Vars.player.admin, AdminTools::notifyAuth);
        var login = new AuthWindow(auth);
        var bans = new BanManager(new BanTransport(connection::active, connection::send, Call::sendChatMessage));

        Vars.netClient.addPacketHandler("adm_mod_begin", ignored -> connection.begin());
        Vars.netClient.addPacketHandler("give_ban_data", bans::receive);
        Vars.netClient.addPacketHandler("adm_servers", list -> {
            if (connection.trusted()) Servers.remember(list, connection.host());
        });
        AuthNetwork.install(connection, auth);
        var history = HistoryNetwork.install();
        FreeCamController.get().init();

        Events.run(EventType.Trigger.update, auth::tick);
        Events.on(EventType.ClientServerConnectEvent.class, event -> {
            connection.connect(event.ip, event.port);
            bans.reset();
            login.reset();
            auth.reset(true);
            restoreName();
        });
        Events.on(EventType.ResetEvent.class, event -> {
            connection.reset();
            bans.reset();
            login.reset();
            auth.reset(false);
            restoreName();
        });
        Events.on(EventType.WorldLoadEvent.class, event -> {
            connection.hello();
            if (connection.active()) auth.requestStatus();
        });
        Events.on(EventType.ClientLoadEvent.class, event -> {
            var ui = new UIController(login, history);
            installChatGuard(login);
            settings(ui, auth, login);
            if (!development(ui)) Updater.check(Vars.mods.getMod(AdminTools.class));
        });
    }

    private static void restoreName() {
        if (Vars.player != null) Vars.player.name(Core.settings.getString("name"));
    }

    private static void notifyAuth(String key) {
        String text = Core.bundle.format("admintools.auth." + key, AuthManager.MIN_PASSWORD_LENGTH);
        switch (key) {
            case "success" -> ToastManager.success(text);
            case "logged_out" -> ToastManager.info(text);
            default -> ToastManager.error(text);
        }
    }

    private static void installChatGuard(AuthWindow login) {
        try {
            TextField chat = Reflect.get(Vars.ui.chatfrag, "chatfield");
            new ChatGuard(chat, accidental -> {
                if (Vars.ui.chatfrag.shown()) Vars.ui.chatfrag.hide();
                if (accidental) ToastManager.error(Core.bundle.get("admintools.chat.leak_blocked"));
                login.show();
            });
        } catch (RuntimeException incompatible) {
            Log.err("[AdminTools] Cannot protect chat input", incompatible);
        }
    }

    /** Mindustry builds a category once, so a box that something else can change follows its state every frame. */
    private static void settings(UIController ui, AuthManager auth, AuthWindow login) {
        Vars.ui.settings.addCategory("@admintools.category", Icon.admin, t -> {
            t.button("@admintools.settings.auth", Icon.lock, login::show)
                    .size(260f, Kit.FIELD_HEIGHT).pad(Kit.BAND_MARGIN).left().row();
            t.check("@admintools.settings.autologin", auth.autoLogin(), value -> {
                if (value != auth.autoLogin()) auth.autoLogin(value);
            }).checked(box -> auth.autoLogin()).left().row();
            t.check("@admintools.settings.hide_all", ui.isHideAll(), ui::setHideAll).left().row();
            window(t, "@admintools.settings.history", ui.historyWindow);
            window(t, "@admintools.settings.portal", ui.portalWindow);
            var camera = FreeCamController.get();
            t.check("@admintools.settings.freecam", camera.isEnabled(), camera::setEnabled).left().row();
        });
    }

    private static void window(Table table, String text, FloatingWindow window) {
        table.check(text, window.isOpen(), value -> {
            if (value != window.isOpen()) window.toggle();
        }).checked(box -> window.isOpen()).left().row();
    }

    /** Starts the developer harness when a run asks for it; such runs never update themselves. */
    private static boolean development(UIController ui) {
        if (System.getProperty("admintools.screen") == null && System.getProperty("admintools.dev") == null
                && System.getProperty("admintools.screenshot") == null) return false;
        try {
            Class.forName("admintools.dev.DevHarness").getMethod("init", UIController.class).invoke(null, ui);
        } catch (ClassNotFoundException release) {
            // The distribution jar excludes developer tools.
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("AdminTools developer harness failed", error);
        }
        return true;
    }
}
