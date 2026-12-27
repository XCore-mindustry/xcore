package admintools.ban;

import admintools.ban.BanController.Event;
import admintools.ban.BanModel.Draft;
import admintools.ban.BanModel.Target;
import com.google.gson.JsonParser;
import mindustry.ui.builder.MenuResult;
import mindustry.ui.builder.UiBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.xcore.ui.LocalizerResolver;
import org.xcore.ui.UiPackets;
import org.xcore.ui.kit.Screen;
import org.xcore.ui.runtime.ControllerContext;
import org.xcore.ui.runtime.UiSession;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class BanControllerTest implements UiSession.DeliveryGateway, ControllerContext {
    private final Target target = BanTransport.decode("{\"pid\":42,\"name\":\"[red]one[]\"}");
    private final List<String> commands = new ArrayList<>();
    private boolean online = true;
    private BanTransport.Rollback mode = BanTransport.Rollback.PACKET;
    private final BanTransport transport = new BanTransport(() -> online,
            (type, text) -> commands.add(type + " " + text), commands::add, () -> mode);
    private final BanController controller = new BanController(transport, id -> "reason" + id, () -> Screen.SMALL);
    private final UiSession<BanModel, Event> session = UiSession.start(controller, BanModel.open(target, "reason1"),
            this, this, LocalizerResolver.IDENTITY);
    private int hides;
    private int feedback;

    @Override public String playerId() { return "local"; }
    @Override public void close() { session.close(); }
    @Override public void show(String player, long token, UiBuilder.NodeBuilder<?> tree) {
        assertTrue(UiPackets.fits(tree));
    }
    @Override public void update(String player, long token, String id, UiBuilder.NodeBuilder<?> tree) {
        if (BanController.FEEDBACK.path().equals(id)) feedback++;
    }
    @Override public void hide(String player) {
        hides++;
        assertFalse(session.isActive());
        assertTrue(commands.isEmpty());
        session.dispatch(BanController.Cancel.INSTANCE);
    }

    private static String span(String action, Long duration) {
        return BanView.span(new BanModel.Past(action, "", "", duration, 0), "forever");
    }

    private static MenuResult form(String action, String reason, String duration, boolean rollback) {
        MenuResult result = new MenuResult(action);
        result.values.put("ban.reason", reason);
        result.values.put("ban.duration", duration);
        result.values.put("ban.rollback", rollback);
        return result;
    }

    @Test
    void initialServerDefaultsAndMissingOptionalKeys() {
        session.open();
        assertEquals(new Draft("reason1", "1d", false), session.model().draft());
        var server = BanTransport.decode("{\"pid\":42,\"duration\":\"0\",\"reason\":\"Not Specified\"}");
        assertEquals("", server.name());
        assertEquals(session.model().draft(), BanModel.open(server, "reason1").draft());
        assertNull(controller.parseEvent(new MenuResult("duration.0")));
        assertNull(controller.parseEvent(new MenuResult("reason.99")));
    }

    @Test
    void presetKeepsBothOtherValuesEvenWhenOnlyTheOptionsWereRebuilt() {
        session.open();
        session.handle(form("duration.3d", "manual", "7h", true));
        assertEquals(new Draft("manual", "3d", true), session.model().draft());
        session.dispatch(new BanController.Edit(new Draft("manual", "4h", true)));
        session.handle(new MenuResult("reason.3"));
        assertEquals(new Draft("reason3", "4h", true), session.model().draft());
        assertTrue(commands.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "0", "0d", "4m0s", "-3d", "1.5", "x1h", "1h2", "2w3days",
            "1d 2h", "9999999999", "2147483647y", "200000000y200000000y", "1h\n2h",
            "1001d", "1001", "1000d1s", "3y", "perm1d", "permanently"})
    void badDurationLeavesFormOpenAndDoesNotRollback(String duration) {
        session.open();
        session.handle(form("ban.submit", "reason", duration, true));
        assertTrue(session.isActive());
        assertEquals(1, feedback);
        assertTrue(commands.isEmpty());
        assertEquals(new Draft("reason", duration, true), session.model().draft());
    }

    @Test
    void missingFieldsPreventSubmission() {
        session.open();
        for (String id : List.of("ban.reason", "ban.duration", "ban.rollback")) {
            MenuResult result = form("ban.submit", "text", "1d", true);
            result.values.remove(id);
            session.handle(result);
        }
        assertEquals(3, feedback);
        assertTrue(commands.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"3", "1s", "1h30m", "2w3d6h20m1s", "1y", "1000d", "1000"})
    void oneSubmissionWithRollbackEvenAfterDoubleClickAndHidden(String duration) {
        session.open();
        var result = form("ban.submit", "   quote \" and \\   ", duration, true);
        result.values.put("pid", 90);
        session.handle(result);
        session.handle(result);
        assertEquals(1, hides);
        assertEquals(1, commands.size(), "the rollback travels in the ban, never as a chat command");
        assertTrue(commands.get(0).startsWith("take_ban_data "));
        String payload = commands.get(0).substring("take_ban_data ".length());
        var json = JsonParser.parseString(payload).getAsJsonObject();
        assertEquals(5, json.size());
        assertTrue(json.get("rollback").getAsBoolean());
        assertEquals(target.pid(), json.get("pid").getAsInt());
        assertEquals(target.name(), json.get("name").getAsString());
        assertEquals("quote \" and \\", json.get("reason").getAsString());
        assertEquals(duration, json.get("duration").getAsString());
        var retry = BanModel.open(BanTransport.decode(payload), "reason1");
        assertEquals("quote \" and \\", retry.draft().reason());
        assertEquals(duration, retry.draft().duration());
        assertFalse(retry.draft().rollback());
        assertNotNull(retry.message());
    }

    @Test
    void permanentBanNeedsItsOwnConfirmation() {
        session.open();
        var form = form("ban.submit", "reason", " PERM ", true);
        session.handle(form);
        session.handle(form);
        assertTrue(session.isActive());
        assertTrue(session.model().confirming());
        assertTrue(commands.isEmpty(), "neither one press nor a double click sends a permanent ban");

        session.handle(new MenuResult("ban.back"));
        assertFalse(session.model().confirming());
        assertEquals(new Draft("reason", "perm", true), session.model().draft());

        session.handle(form);
        session.handle(form("ban.confirm", "reason", "perm", true));
        assertEquals(1, commands.size());
        assertTrue(commands.get(0).startsWith("take_ban_data "));
        assertEquals("perm", JsonParser.parseString(commands.get(0).substring("take_ban_data ".length()))
                .getAsJsonObject().get("duration").getAsString());
    }

    @Test
    void aTermTypedOverAPermanentBanIsNotSentByTheConfirmation() {
        session.open();
        session.handle(form("ban.submit", "reason", "perm", false));
        session.handle(form("ban.confirm", "reason", "3d", false));
        assertTrue(session.isActive());
        assertFalse(session.model().confirming());
        assertTrue(commands.isEmpty());
        session.handle(form("ban.submit", "reason", "3d", false));
        assertEquals(1, commands.size());
    }

    @Test
    void serversWithoutBanRollbackGetTheChatCommandFirst() {
        mode = BanTransport.Rollback.CHAT;
        session.open();
        session.handle(form("ban.submit", "reason", "1d", true));
        assertEquals(2, commands.size());
        assertEquals("/rollback 42", commands.get(0));
        assertTrue(commands.get(1).startsWith("take_ban_data "));
        assertFalse(commands.get(1).contains("rollback"));
    }

    @Test
    void noRollbackWasAskedForSoNoneIsSent() {
        for (var server : BanTransport.Rollback.values()) {
            commands.clear();
            mode = server;
            transport.submit(target, new Draft("reason", "1d", false));
            assertEquals(1, commands.size(), server.name());
            assertFalse(commands.get(0).contains("rollback"), server.name());
        }
    }

    @Test
    void emptyReasonDefaultsAndUppercaseDurationNormalizes() {
        session.open();
        session.handle(form("ban.submit", "  ", " 1H ", false));
        assertEquals(new Draft("reason1", "1h", false), session.model().draft());
        assertEquals(1, commands.size());
    }

    @Test
    void repeatedCancelOnlySendsOriginalTargetOnce() {
        session.open();
        session.handle(new MenuResult("ban.cancel"));
        session.dispatch(BanController.Cancel.INSTANCE);
        assertEquals(1, commands.size());
        assertTrue(commands.get(0).startsWith("cancel_ban_data "));
        assertEquals(target, BanTransport.decode(commands.get(0).substring("cancel_ban_data ".length())));
    }

    @Test
    void deduplicatesOpenAndQueuedPidsAndDropsQueueOnReset() {
        var queue = new BanQueue();
        var other = new Target(43, "other", null, null);
        assertSame(target, queue.offer(target));
        assertNull(queue.offer(new Target(42, "replacement", null, null)));
        assertNull(queue.offer(other));
        assertNull(queue.offer(other));
        assertSame(other, queue.finish(target));
        queue.clear();
        assertNull(queue.finish(other));
        assertSame(target, queue.offer(target));
    }

    @Test
    void oldSessionAndOfflineTransportCannotIssueCommands() {
        session.open();
        session.detach();
        session.dispatch(BanController.Cancel.INSTANCE);
        session.handle(form("ban.submit", "reason", "1d", true));
        online = false;
        transport.submit(target, new Draft("reason", "1d", true));
        transport.cancel(target);
        assertTrue(commands.isEmpty());
        assertEquals(0, hides);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{", "null", "[]", "{}", "{pid:0}", "{pid:-4}", "{pid:1.3}",
            "{pid:2147483648}", "{pid:1,reason:[]}", "{pid:\"42\"}", "{pid:2,name:{}}"})
    void malformedPayloadCannotCreateATarget(String text) {
        assertThrows(RuntimeException.class, () -> BanTransport.decode(text));
    }

    @Test
    void pastSanctionsArriveWithTheTargetAndBadEntriesAreDropped() {
        var target = BanTransport.decode("""
                {"pid":7,"name":"griefer","history":[
                 {"action":"BAN","reason":"grief","admin":"Admin","duration":86400000,"at":1700000000000},
                 {"action":"KICK","admin":"Mod","at":1690000000000},
                 {"action":"NOTE","reason":"not a sanction"}]}""");
        assertEquals(List.of(new BanModel.Past("BAN", "grief", "Admin", 86_400_000L, 1_700_000_000_000L),
                new BanModel.Past("KICK", "", "Mod", null, 1_690_000_000_000L)), target.history());
        // A broken list never blocks the form itself.
        assertEquals(List.of(), BanTransport.decode("{\"pid\":7,\"history\":[{\"action\":[]}]}").history());
        assertEquals(List.of(), BanTransport.decode("{\"pid\":7}").history());
        assertEquals("1d", span("BAN", 86_400_000L));
        assertEquals("forever", span("BAN", 3650L * 86_400_000L));
        assertEquals("forever", span("BAN", null));
        assertEquals("", span("KICK", null));
    }
}
