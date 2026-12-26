package admintools.dev;

import admintools.ban.BanManager;
import admintools.ban.BanTransport;
import arc.Core;
import arc.input.KeyCode;
import arc.scene.Element;
import arc.scene.ui.CheckBox;
import arc.scene.ui.Dialog;
import arc.scene.ui.TextButton;
import arc.scene.ui.TextField;
import arc.util.Log;
import arc.util.Strings;
import arc.util.serialization.JsonReader;

import java.util.ArrayList;
import java.util.List;

/** An offline packet sink. This scenario never touches the game network. */
final class BanChecks {
    private static final String FIRST = "{\"name\":\"Griefer_Target\",\"pid\":42}";
    private static final String SECOND = "{\"name\":\"Beta\",\"pid\":45}";

    static void run() {
        var sent = new ArrayList<String>();
        var payloads = new ArrayList<String>();
        var bans = new BanManager(new BanTransport(() -> true, (packet, json) -> {
            sent.add(packet);
            payloads.add(json);
        }, sent::add, () -> BanTransport.Rollback.PACKET));
        bans.receive(FIRST);
        var reason = field("ban.reason");
        var duration = field("ban.duration");
        reason.setText("Edited");
        reason.change();
        duration.setText("0");
        duration.change();
        CheckBox rollback = Core.scene.root.find("ban.rollback");
        rollback.setChecked(true);
        var modal = dialog();
        bans.receive(SECOND);
        bans.receive(FIRST);
        check(field("ban.reason") == reason, "queued target");
        button("admintools.action.ban").fireClick();
        check(sent.isEmpty() && field("ban.duration") == duration, "failed validation");
        button("admintools.ban.time.7d").fireClick();
        check(field("ban.reason").getText().equals("Edited"), "preset overwrote reason");
        var submit = button("admintools.action.ban");
        submit.fireClick();
        submit.fireClick();
        modal.hide();
        check(sent.equals(List.of("take_ban_data")), "duplicate or missing command");
        var data = new JsonReader().parse(payloads.get(0));
        check(data.getString("duration").equals("7d") && data.getString("reason").equals("Edited")
                && data.getBoolean("rollback", false), "wrong payload");
        Core.scene.keyDown(KeyCode.back);
        check(sent.equals(List.of("take_ban_data", "cancel_ban_data"))
                && new JsonReader().parse(payloads.get(1)).getInt("pid") == 45, "Back");
        bans.receive(FIRST);
        dialog().hide(null);
        check(sent.size() == 3 && sent.get(2).equals("cancel_ban_data"), "hidden");
        bans.receive(FIRST);
        bans.reset(false);
        check(sent.size() == 3 && Core.scene.root.find("ban.duration") == null, "reset");
        bans.receive(payloads.get(0));
        CheckBox retry = Core.scene.root.find("ban.rollback");
        check(!retry.isChecked() && field("ban.duration").getText().equals("7d"), "retry");
        bans.reset(false);
        bans.receive(FIRST);
        button("admintools.ban.time.perm").fireClick();
        button("admintools.action.ban").fireClick();
        check(sent.size() == 3 && field("ban.duration").getText().equals("perm"), "permanent ban without confirmation");
        button("admintools.action.ban_permanent").fireClick();
        check(sent.size() == 4 && new JsonReader().parse(payloads.get(3)).getString("duration").equals("perm"), "permanent ban");
        Log.info("[AdminTools] Ban checks passed");
    }

    private static TextField field(String id) {
        return Core.scene.root.find(id);
    }

    private static Dialog dialog() {
        Element parent = field("ban.reason");
        while (!(parent instanceof Dialog)) parent = parent.parent;
        return (Dialog) parent;
    }

    private static TextButton button(String key) {
        return dialog().find(e -> e instanceof TextButton b && !(b instanceof CheckBox)
                && Strings.stripColors(b.getText()).endsWith(Core.bundle.get(key)));
    }

    private static void check(boolean ok, String step) {
        if (!ok) throw new AssertionError("Ban: " + step);
    }
}
