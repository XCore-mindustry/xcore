package admintools.ui.window;

import admintools.ui.window.WindowLayout.Area;

import static admintools.ui.window.WindowLayout.MARGIN;

/**
 * What a window keeps between screens and sessions. The position is the share of the free space to the left of and
 * below the window, so a window by the right edge stays there after a rotation and a centered one stays centered.
 * The size is the one the player chose: a small screen shrinks the window, a larger one gives the size back.
 */
public record WindowState(float x, float y, float width, float height, boolean open, boolean collapsed) {
    private static final String VERSION = "1";

    public static WindowState of(WindowLayout layout, boolean open, Area screen, float header) {
        return new WindowState(0.5f, 1f, layout.width(), layout.height(), open, layout.collapsed())
                .at(layout, screen, header);
    }

    /** The window on this screen. */
    public WindowLayout resolve(Area screen, WindowSpec spec, float header) {
        var sized = new WindowLayout(0f, screen.height(), width, height, collapsed).fit(screen, spec, header);
        float visible = sized.visibleHeight(header);
        float left = MARGIN + share(x) * free(screen.width(), sized.width());
        float bottom = MARGIN + share(y) * free(screen.height(), visible);
        return new WindowLayout(left, bottom + visible, sized.width(), sized.height(), collapsed).fit(screen, spec, header);
    }

    /**
     * The same size and flags at the layout's position. On an axis the window fills, the position says nothing, so
     * the share it had stays for a larger screen.
     */
    public WindowState at(WindowLayout layout, Area screen, float header) {
        float freeX = free(screen.width(), layout.width()), freeY = free(screen.height(), layout.visibleHeight(header));
        float nx = freeX <= 0f ? x : share((layout.left() - MARGIN) / freeX);
        float ny = freeY <= 0f ? y : share((layout.bottom(header) - MARGIN) / freeY);
        return new WindowState(nx, ny, width, height, open, collapsed);
    }

    public WindowState collapsed(boolean value) {
        return new WindowState(x, y, width, height, open, value);
    }

    /** The layout's size becomes the chosen one. */
    public WindowState sized(WindowLayout layout, Area screen, float header) {
        return new WindowState(x, y, layout.width(), layout.height(), open, collapsed).at(layout, screen, header);
    }

    public WindowState opened(boolean value) {
        return new WindowState(x, y, width, height, value, collapsed);
    }

    /** {@code 1;x;y;width;height;open;collapsed}, with 0 and 1 for the flags. */
    public String encode() {
        return String.join(";", VERSION, number(x), number(y), number(width), number(height),
                open ? "1" : "0", collapsed ? "1" : "0");
    }

    /** Null for anything this version did not write, so a damaged value falls back to the default. */
    public static WindowState decode(String text) {
        if (text == null) return null;
        String[] parts = text.split(";", -1);
        if (parts.length != 7 || !VERSION.equals(parts[0])) return null;
        try {
            float x = Float.parseFloat(parts[1]), y = Float.parseFloat(parts[2]);
            float width = Float.parseFloat(parts[3]), height = Float.parseFloat(parts[4]);
            if (!finite(x, y, width, height) || width <= 0f || height <= 0f) return null;
            Boolean open = flag(parts[5]), collapsed = flag(parts[6]);
            if (open == null || collapsed == null) return null;
            return new WindowState(share(x), share(y), width, height, open, collapsed);
        } catch (NumberFormatException invalid) {
            return null;
        }
    }

    private static float free(float screen, float size) {
        return screen - 2 * MARGIN - size;
    }

    private static float share(float value) {
        return Float.isFinite(value) ? WindowLayout.clamp(value, 0f, 1f) : 0.5f;
    }

    private static boolean finite(float... values) {
        for (float value : values) if (!Float.isFinite(value)) return false;
        return true;
    }

    private static Boolean flag(String value) {
        return switch (value) {
            case "1" -> true;
            case "0" -> false;
            default -> null;
        };
    }

    /** Exact and the same in every locale. */
    private static String number(float value) {
        return Float.toString(value);
    }
}
