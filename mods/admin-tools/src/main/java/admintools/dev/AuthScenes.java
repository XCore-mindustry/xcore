package admintools.dev;

import admintools.auth.AuthManager;
import admintools.auth.AuthWindow;
import admintools.client.ClientSession;
import arc.Settings;
import org.xcore.protocol.packet.auth.AuthResultPacket;
import org.xcore.protocol.packet.auth.AuthStatusPacket;
import org.xcore.protocol.packet.auth.DiscordLinkInfoPacket;

/** Deterministic mock account. Network and credentials never leave this fixture. */
final class AuthScenes {
    static void show(String screen) {
        var connection = new ClientSession("dev", () -> true, (name, body) -> {}, Runnable::run,
                System::currentTimeMillis);
        var auth = new AuthManager(connection, new Settings(), () -> false, key -> {});
        if (!screen.equals("auth_offline")) {
            connection.connect(ClientSession.HOST, ClientSession.FIRST_PORT);
            connection.begin();
            if (!screen.equals("auth_wait")) {
                boolean linked = !screen.equals("auth_link") && !screen.equals("auth_code");
                auth.status(new AuthStatusPacket(linked, linked ? "Beta" : "", linked && !screen.equals("auth_no_role"),
                        !screen.equals("auth_new"), screen.equals("auth_admin"), 1));
                if (screen.equals("auth_code")) {
                    auth.requestLink();
                    auth.linkInfo(new DiscordLinkInfoPacket(true, "DEMO42", System.currentTimeMillis() + 300_000, ""));
                }
                if (screen.equals("auth_pending") || screen.equals("auth_error")) {
                    auth.login("synthetic", false, false);
                    if (screen.equals("auth_error")) auth.result(new AuthResultPacket(1, "WRONG_PASSWORD", ""));
                }
            }
        }
        new AuthWindow(auth).show();
    }
}
