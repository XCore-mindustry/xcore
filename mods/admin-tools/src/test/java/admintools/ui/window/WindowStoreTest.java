package admintools.ui.window;

import admintools.ui.window.WindowLayout.Area;
import arc.Settings;
import org.junit.jupiter.api.Test;

import static admintools.ui.window.WindowLayoutTest.HEADER;
import static admintools.ui.window.WindowLayoutTest.SCREEN;
import static admintools.ui.window.WindowLayoutTest.SPEC;
import static org.junit.jupiter.api.Assertions.*;

class WindowStoreTest {
    private final Settings settings = new Settings() {
        @Override public void saveValues() {}
    };
    private final WindowStore store = new WindowStore(settings);

    @Test
    void nothingSavedMeansNoState() {
        assertNull(store.window(SPEC, SCREEN, HEADER));
        assertNull(store.dock(SCREEN, collapsed -> fail("no legacy dock to measure")));
    }

    @Test
    void savesAndLoadsOneValuePerWindow() {
        var state = new WindowState(0.25f, 0.75f, 420f, 310f, true, false);
        store.save(SPEC.id(), state);
        assertEquals(state, store.window(SPEC, SCREEN, HEADER));
        assertEquals(state.encode(), settings.getString(WindowStore.PREFIX + SPEC.id()));
    }

    @Test
    void anOldWindowIsConvertedOnceAndItsKeysRemoved() {
        String key = "lucid_win_" + SPEC.id() + "_";
        // The old corner was the expanded window's bottom left, as a share of the screen.
        settings.put(key + "x", 0.25f);
        settings.put(key + "y", 0.5f);
        settings.put(key + "w", 420f);
        settings.put(key + "h", 300f);
        settings.put(key + "collapsed", true);
        settings.put(key + "open", true);
        var state = store.window(SPEC, SCREEN, HEADER);
        var layout = state.resolve(SCREEN, SPEC, HEADER);
        assertEquals(300f, layout.left(), 0.01f);
        assertEquals(700f, layout.top(), 0.01f, "the title bar stays where the old release drew it");
        assertTrue(state.open());
        assertTrue(state.collapsed());
        for (String field : new String[]{"x", "y", "w", "h", "collapsed", "open"}) assertFalse(settings.has(key + field));
        assertEquals(state, store.window(SPEC, SCREEN, HEADER), "the converted value is saved");
    }

    @Test
    void theOldDockIsConverted() {
        settings.put("lucid_dock_x", 0.5f);
        settings.put("lucid_dock_y", 0.9f);
        settings.put("lucid_dock_collapsed", true);
        // The old corner was that of the collapsed dock, so its share is taken at the collapsed size.
        var state = store.dock(SCREEN, collapsed -> new Area(collapsed ? 80f : 200f, 40f));
        var layout = state.resolve(SCREEN, WindowSpec.of(QuickDock.ID, "", null, SPEC.accent(), 80f, 40f), 40f);
        assertEquals(600f, layout.left(), 0.01f);
        assertEquals(760f, layout.top(), 0.01f);
        assertTrue(state.collapsed());
        assertFalse(settings.has("lucid_dock_x"));
    }

    @Test
    void anotherWindowsOldKeysAreLeftAlone() {
        settings.put("lucid_win_stats_x", 0.1f);
        settings.put("lucid_win_stats_y", 0.1f);
        assertNull(store.window(SPEC, SCREEN, HEADER));
        assertTrue(settings.has("lucid_win_stats_x"));
    }
}
