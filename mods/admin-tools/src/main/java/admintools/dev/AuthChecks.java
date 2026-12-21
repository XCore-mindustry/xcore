package admintools.dev;

import admintools.auth.AuthManager;
import admintools.auth.AuthWindow;
import admintools.auth.AuthWire;
import admintools.client.ClientSession;
import admintools.client.input.ChatGuard;
import arc.Core;
import arc.Settings;
import arc.scene.ui.ImageButton;
import arc.scene.ui.TextButton;
import arc.scene.ui.TextField;
import arc.scene.ui.layout.Table;
import arc.util.Log;
import org.xcore.protocol.packet.auth.AuthLoginPacket;
import org.xcore.protocol.packet.auth.AuthStatusPacket;

import java.util.ArrayList;
import java.util.List;

final class AuthChecks {
    static void run() {
        var logins = new ArrayList<AuthLoginPacket>();
        var connection = new ClientSession("dev", () -> true, (name, body) -> {
            if ("adm_auth_login".equals(name)) logins.add(AuthWire.read(AuthLoginPacket.class, body));
        }, Runnable::run, System::currentTimeMillis);
        connection.connect(ClientSession.HOST, 7000);
        connection.begin();
        var auth = new AuthManager(connection, new Settings(), () -> false, key -> {});
        var window = new AuthWindow(auth);
        window.show();
        window.show();
        check(Core.scene.root.find("auth.input") == null, "credentials before status");
        auth.status(new AuthStatusPacket(true, "Beta", true, true, false, 1));
        Table holder = Core.scene.root.find("auth.input");
        TextField field = holder.find(e -> e instanceof TextField);
        check(field.name == null && field.isPasswordMode(), "unregistered masked field");
        field.setText("synthetic-input");
        ImageButton eye = holder.find(e -> e instanceof ImageButton);
        eye.fireClick();
        check(!field.isPasswordMode(), "reveal");
        TextButton login = Core.scene.root.find(e -> e instanceof TextButton b
                && b.getText().toString().equals(Core.bundle.get("admintools.auth.login")));
        login.fireClick();
        login.fireClick();
        check(logins.size() == 1 && "synthetic-input".equals(logins.get(0).password), "single submission");
        check(field.getText().isEmpty() && field.isPasswordMode(), "discard secret");
        window.reset(false);
        for (String prefix : List.of("", "/t ", "/a ")) {
            for (String name : List.of("/login ", "/xl ", "login ", "xl ")) {
                var chat = new TextField();
                new ChatGuard(chat, accidental -> check(accidental == !name.startsWith("/"), "chat route"));
                chat.setText(prefix + name + "synthetic-input");
                check(chat.getText().isEmpty(), "mobile immediate send");
            }
        }
        Log.info("[AdminTools] Auth checks passed");
    }

    private static void check(boolean ok, String step) {
        if (!ok) throw new AssertionError("Auth: " + step);
    }
}
