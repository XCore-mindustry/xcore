package admintools.history;

import admintools.client.ui.PanelSize;
import arc.util.io.Writes;
import mindustry.ui.builder.MenuResult;
import mindustry.ui.builder.UiBuilder;
import org.junit.jupiter.api.Test;
import org.xcore.ui.LocalizerResolver;
import org.xcore.ui.UiPackets;
import org.xcore.ui.runtime.ControllerContext;
import org.xcore.ui.runtime.UiSession;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class HistoryControllerTest implements UiSession.DeliveryGateway, ControllerContext {
    private PanelSize size = new PanelSize(560f, 330f);
    private int loads;
    private final List<Integer> copied = new ArrayList<>();
    private final List<String> patches = new ArrayList<>();
    private int shows;
    private String patch = "";
    private final List<Integer> rollback = new ArrayList<>();
    private boolean available;
    private final HistoryController controller = new HistoryController(
            () -> size, () -> loads++, copied::add, () -> available, rollback::add);

    @Override public String playerId() { return "local"; }
    @Override public void close() {}
    @Override public void show(String player, long token, UiBuilder.NodeBuilder<?> tree) {
        shows++;
        assertTrue(UiPackets.fits(tree));
    }
    @Override public void update(String player, long token, String id, UiBuilder.NodeBuilder<?> tree) {
        patches.add(id);
        var bytes = new ByteArrayOutputStream();
        tree.write(new Writes(new DataOutputStream(bytes)));
        patch = bytes.toString(StandardCharsets.UTF_8);
        assertTrue(UiPackets.fits(tree));
    }
    @Override public void hide(String player) {}

    private static HistoryRow row(long id, String player, long seconds, String config) {
        var entry = new HistoryEntry();
        entry.sequence = id;
        entry.name = player;
        entry.time = seconds;
        entry.config = config;
        return HistoryRow.of(entry, "block", "#", entry.action);
    }

    private static HistoryTransport.Snapshot data(long selection, boolean more, HistoryRow... rows) {
        return new HistoryTransport.Snapshot(selection, List.of(rows), true, false, false, more, false);
    }

    private static HistoryRow[] rows(int count) {
        var rows = new HistoryRow[count];
        for (int i = 0; i < count; i++) rows[i] = row(i + 1, i % 2 == 0 ? "[red]Alpha[]" : "beta", i, "cfg" + i);
        return rows;
    }

    private UiSession<HistoryModel, HistoryController.Event> open(HistoryTransport.Snapshot data) {
        var session = UiSession.start(controller, HistoryModel.initial(data), this, this, LocalizerResolver.IDENTITY);
        session.open();
        return session;
    }

    @Test
    void rollbackRequiresCapabilityAndASelectedPid() {
        var session = open(data(1, false, row(1, "[gold]Quasar[] #482", 12, "")));
        session.handle(new MenuResult("history.select.1"));
        session.handle(new MenuResult("history.rollback"));
        assertTrue(rollback.isEmpty());
        available = true;
        session.handle(new MenuResult("history.rollback"));
        session.handle(new MenuResult("history.select.1"));
        session.handle(new MenuResult("history.rollback"));
        assertEquals(List.of(482), rollback);
    }

    @Test
    void refreshShowsOrHidesTheRollbackButtonOfTheOpenRow() {
        var data = data(1, false, row(1, "Quasar #482", 12, ""));
        var session = open(data);
        session.handle(new MenuResult("history.select.1"));
        assertFalse(patch.contains("history.rollback"));
        for (boolean access : new boolean[]{true, false}) {
            available = access;
            session.dispatch(new HistoryController.Refresh(data));
            assertTrue(patch.contains("history.copy"), "the row stays open");
            assertEquals(access, patch.contains("history.rollback"));
        }
    }

    @Test
    void zeroAndNegativePidsWorkButAnUnknownOneDoesNot() {
        available = true;
        // "#?" is TileLogger's mark for an unknown id; the number before it is part of the nickname.
        var session = open(data(1, false, row(1, "Guest [gray]#[white]0", 1, ""), row(2, "Event [gray]#[white]-12", 2, ""),
                row(3, "Fake #482 [gray]#[white]?", 3, "")));
        for (int id = 1; id <= 3; id++) {
            session.handle(new MenuResult("history.select." + id));
            session.handle(new MenuResult("history.copy"));
            session.handle(new MenuResult("history.rollback"));
        }
        assertEquals(List.of(0, -12), copied);
        assertEquals(List.of(0, -12), rollback);
    }

    @Test
    void searchIgnoresCaseAndColorsAndOpensFirstPage() {
        var session = open(data(1, false, rows(20)));
        session.handle(new MenuResult("history.next"));
        assertEquals(1, session.model().page());
        session.dispatch(new HistoryController.Search("ALPHA"));
        assertEquals(0, session.model().page());
        assertEquals(10, session.model().matches().size());
        session.dispatch(new HistoryController.Search("red"));
        assertTrue(session.model().matches().isEmpty(), "color tags are not searchable");
        assertEquals(List.of("history/results", "history/results", "history/results"), patches);
    }

    @Test
    void pagesHoldSevenRowsAndRefreshKeepsThePage() {
        var session = open(data(1, true, rows(20)));
        assertEquals(3, session.model().pages());
        session.handle(new MenuResult("history.next"));
        session.handle(new MenuResult("history.next"));
        session.handle(new MenuResult("history.next"));
        assertEquals(2, session.model().page());
        assertEquals(6, session.model().visible().size());
        assertEquals(0, loads, "local paging never asks the server");

        session.dispatch(new HistoryController.Refresh(data(1, false, rows(25))));
        assertEquals(2, session.model().page());
        session.dispatch(new HistoryController.Refresh(data(2, false, rows(25))));
        assertEquals(0, session.model().page(), "a new tile starts from the first page");
    }

    @Test
    void aFurtherPageKeepsTheOpenRowButANewTileClosesIt() {
        var session = open(data(1, true, rows(5)));
        session.handle(new MenuResult("history.select.3"));
        session.dispatch(new HistoryController.Refresh(data(1, false, rows(6))));
        assertEquals(3, session.model().selected(), "loading more keeps the open row");
        session.dispatch(new HistoryController.Refresh(data(2, false, rows(6))));
        assertEquals(0, session.model().selected(), "another tile starts closed");
    }

    @Test
    void timeSortComparesSecondsNotText() {
        var session = open(data(1, false, row(1, "a", 9, ""), row(2, "b", 10, ""), row(3, "c", 100, "")));
        session.handle(new MenuResult("history.sort.TIME"));
        assertEquals(List.of(9L, 10L, 100L), session.model().matches().stream().map(HistoryRow::seconds).toList());
    }

    @Test
    void moreRunsOnlyWhenTheServerHasACursor() {
        var session = open(data(1, false, rows(3)));
        session.handle(new MenuResult("history.more"));
        assertEquals(0, loads);
        session.dispatch(new HistoryController.Refresh(data(1, true, rows(3))));
        session.handle(new MenuResult("history.more"));
        assertEquals(1, loads);
    }

    @Test
    void longConfigurationIsSplitByCodePointsAndFitsAPacket() {
        String config = "😀".repeat(1500);
        var session = open(data(1, false, row(1, "a", 0, config)));
        session.handle(new MenuResult("history.select.1"));
        var model = session.model();
        var row = model.visible().get(0);
        assertEquals(3, HistoryModel.parts(row));
        var text = new StringBuilder();
        for (int i = 0; i < 3; i++) {
            text.append(session.model().detail(row));
            session.handle(new MenuResult("history.part.next"));
        }
        assertEquals(config, text.toString());
        assertEquals("history/results/rows", patches.get(patches.size() - 1));
    }

    @Test
    void narrowAndShortPanelsRender() {
        size = new PanelSize(300f, 200f);
        open(data(1, true, rows(20)));
        size = new PanelSize(300f, 600f);
        open(data(1, false));
        assertEquals(2, shows);
    }

    @Test
    void unknownOrMalformedActionsAreIgnored() {
        var session = open(data(1, false, rows(3)));
        var before = session.model();
        session.handle(new MenuResult("history.select.x"));
        session.handle(new MenuResult("history.sort.NOPE"));
        assertSame(before, session.model());
    }

    @Test
    void actionKindsMapToClientKeysExceptLegacyPackets() {
        var entry = new HistoryEntry();
        entry.action_kind = 2;
        assertEquals("admintools.history.action.build_completed", HistoryRow.actionKey(entry));
        entry.action_kind = 255;
        assertEquals("admintools.history.action.legacy", HistoryRow.actionKey(entry));
        entry.action_kind = 42;
        assertNull(HistoryRow.actionKey(entry));
        entry.action_kind = 0;
        entry.legacy = true;
        assertNull(HistoryRow.actionKey(entry), "old packets have no kind, so 0 is not a baseline");
    }

    @Test
    void theSelectedRowCopiesItsAuthorsPidOnlyWhenKnown() {
        var known = new HistoryEntry();
        known.sequence = 1;
        // As TileLogger sends it: the server appends the id, so a number inside the nickname cannot pose as one.
        known.name = "Alpha #7 [[gray]#[[white]42";
        var unknown = new HistoryEntry();
        unknown.sequence = 2;
        unknown.name = "@sharded";
        var cut = new HistoryEntry();
        cut.sequence = 3;
        cut.name = "x".repeat(125) + " #4";
        var session = open(data(1, false, HistoryRow.of(known, "block", "#", ""), HistoryRow.of(unknown, "block", "#", ""),
                HistoryRow.of(cut, "block", "#", "")));

        session.handle(new MenuResult("history.copy"));
        assertTrue(copied.isEmpty(), "nothing is selected yet");
        session.handle(new MenuResult("history.select.1"));
        session.handle(new MenuResult("history.copy"));
        session.handle(new MenuResult("history.select.2"));
        session.handle(new MenuResult("history.copy"));
        session.handle(new MenuResult("history.select.3"));
        session.handle(new MenuResult("history.copy"));
        assertEquals(List.of(42), copied);
    }
}
