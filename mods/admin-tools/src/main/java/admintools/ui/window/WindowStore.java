package admintools.ui.window;

import admintools.ui.window.WindowLayout.Area;
import arc.Settings;

import java.util.function.Function;

/**
 * The only place that reads or writes window settings: one value per window and one for the dock. Older releases
 * kept six {@code lucid_win_<id>_*} keys per window and three {@code lucid_dock_*}; they are read once, converted
 * and removed. Keys of windows that no longer exist are left alone.
 */
public final class WindowStore {
    static final String PREFIX = "admintools-window-";
    private static final String[] LEGACY_FIELDS = {"x", "y", "w", "h", "collapsed", "open"};
    private final Settings settings;

    public WindowStore(Settings settings) {
        this.settings = settings;
    }

    /** The window's saved state, or null when there is none. */
    public WindowState window(WindowSpec spec, Area screen, float header) {
        var saved = WindowState.decode(settings.getString(PREFIX + spec.id(), null));
        if (saved != null) return saved;
        // The old corner was that of the expanded window, as a share of the screen; the size was in UI units.
        String key = "lucid_win_" + spec.id() + "_";
        var corner = legacyCorner(key, screen);
        if (corner == null) return null;
        float width = settings.getFloat(key + "w", spec.defaultWidth());
        float height = settings.getFloat(key + "h", spec.defaultHeight());
        boolean open = settings.getBool(key + "open", false), collapsed = settings.getBool(key + "collapsed", false);
        removeLegacy(key);
        if (!(width > 0f) || !(height > 0f)) return null;
        var layout = new WindowLayout(corner[0], corner[1] + height, width, height, collapsed);
        return migrated(spec.id(), WindowState.of(layout, open, screen, header));
    }

    /**
     * The dock's saved state, or null when there is none.
     *
     * @param shape the dock's size, collapsed or not, with all its buttons
     */
    public WindowState dock(Area screen, Function<Boolean, Area> shape) {
        var saved = WindowState.decode(settings.getString(PREFIX + QuickDock.ID, null));
        if (saved != null) return saved;
        // The old corner was that of whatever the dock showed.
        String key = "lucid_dock_";
        var corner = legacyCorner(key, screen);
        if (corner == null) return null;
        boolean collapsed = settings.getBool(key + "collapsed", false);
        removeLegacy(key);
        var size = shape.apply(collapsed);
        var layout = new WindowLayout(corner[0], corner[1] + size.height(), size.width(), size.height(), false);
        return migrated(QuickDock.ID, WindowState.of(layout, true, screen, size.height()).collapsed(collapsed));
    }

    public void save(String id, WindowState state) {
        settings.put(PREFIX + id, state.encode());
        settings.saveValues();
    }

    private float[] legacyCorner(String key, Area screen) {
        if (!settings.has(key + "x") || !settings.has(key + "y")) return null;
        float left = settings.getFloat(key + "x", 0.5f) * screen.width();
        float bottom = settings.getFloat(key + "y", 0.5f) * screen.height();
        if (Float.isFinite(left) && Float.isFinite(bottom)) return new float[]{left, bottom};
        removeLegacy(key);
        return null;
    }

    private void removeLegacy(String key) {
        for (String field : LEGACY_FIELDS) settings.remove(key + field);
    }

    private WindowState migrated(String id, WindowState state) {
        save(id, state);
        return state;
    }
}
