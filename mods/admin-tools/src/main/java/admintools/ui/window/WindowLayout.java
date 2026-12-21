package admintools.ui.window;

import java.util.ArrayList;
import java.util.List;

/**
 * Where a window is on the current screen, in UI units with the origin at the bottom left. The top edge is the
 * anchor: collapsing, expanding and resizing from the bottom grip never move the title bar. Every rule of the
 * window shell is a pure function here, so none of it needs a running game to be tested.
 */
public record WindowLayout(float left, float top, float width, float height, boolean collapsed) {
    /** Space kept between a window and the screen edge. */
    public static final float MARGIN = 6f;
    /** An edge this close to the screen margin or to another window's edge snaps to it. */
    public static final float SNAP = 12f;
    /** Space between two windows that snapped side by side. */
    public static final float GAP = 4f;
    /** Each new window opens this much lower and further right than the one before. */
    public static final float CASCADE = 28f;

    /** The screen in UI units. */
    public record Area(float width, float height) {}

    /** A window's outline. */
    public record Box(float left, float bottom, float right, float top) {}

    /** A new window: its default size, centered, cascaded by its creation order. */
    public static WindowLayout initial(WindowSpec spec, Area screen, int index, float header) {
        float left = (screen.width() - spec.defaultWidth()) / 2f + index * CASCADE;
        float top = (screen.height() + spec.defaultHeight()) / 2f - index * CASCADE;
        return new WindowLayout(left, top, spec.defaultWidth(), spec.defaultHeight(), false).fit(screen, spec, header);
    }

    /** A collapsed window shows only its header. */
    public float visibleHeight(float header) {
        return collapsed ? header : height;
    }

    public float bottom(float header) {
        return top - visibleHeight(header);
    }

    public float right() {
        return left + width;
    }

    public Box box(float header) {
        return new Box(left, bottom(header), right(), top);
    }

    public WindowLayout moved(float dx, float dy) {
        return new WindowLayout(left + dx, top + dy, width, height, collapsed);
    }

    /** The grip is at the bottom right: dragging it down (a negative dy) makes the window taller. */
    public WindowLayout resized(float dx, float dy, WindowSpec spec) {
        return new WindowLayout(left, top, Math.max(spec.minWidth(), width + dx), Math.max(spec.minHeight(), height - dy),
                collapsed);
    }

    public WindowLayout collapsed(boolean value) {
        return new WindowLayout(left, top, width, height, value);
    }

    /**
     * Shrinks the window to the screen, never below its minimum unless the screen itself is smaller, then moves it
     * so that everything it shows stays inside the margins.
     */
    public WindowLayout fit(Area screen, WindowSpec spec, float header) {
        float maxWidth = Math.max(1f, screen.width() - 2 * MARGIN);
        float maxHeight = Math.max(1f, screen.height() - 2 * MARGIN);
        float w = Math.min(Math.max(width, Math.min(spec.minWidth(), maxWidth)), maxWidth);
        float h = Math.min(Math.max(height, Math.min(spec.minHeight(), maxHeight)), maxHeight);
        float visible = collapsed ? Math.min(header, maxHeight) : h;
        float x = clamp(left, MARGIN, screen.width() - MARGIN - w);
        float y = clamp(top, MARGIN + visible, screen.height() - MARGIN);
        return new WindowLayout(x, y, w, h, collapsed);
    }

    /**
     * Pulls the nearest edge on each axis to the screen margin, or to an edge of a window it touches or lines up
     * with, when it is within {@link #SNAP}. The size never changes.
     */
    public WindowLayout snapped(Area screen, List<Box> others, float header) {
        var self = box(header);
        // The low edge goes to the margin, beside a window's high side or in line with its low side; and back.
        List<Float> left = new ArrayList<>(List.of(MARGIN)), right = new ArrayList<>(List.of(screen.width() - MARGIN));
        List<Float> bottom = new ArrayList<>(List.of(MARGIN)), top = new ArrayList<>(List.of(screen.height() - MARGIN));
        for (var other : others) {
            if (near(self.bottom(), self.top(), other.bottom(), other.top())) {
                left.addAll(List.of(other.right() + GAP, other.left()));
                right.addAll(List.of(other.left() - GAP, other.right()));
            }
            if (near(self.left(), self.right(), other.left(), other.right())) {
                bottom.addAll(List.of(other.top() + GAP, other.bottom()));
                top.addAll(List.of(other.bottom() - GAP, other.top()));
            }
        }
        return moved(shift(self.left(), left, self.right(), right), shift(self.bottom(), bottom, self.top(), top));
    }

    /** Two ranges are neighbours when they overlap or are at most one snap apart. */
    private static boolean near(float from, float to, float otherFrom, float otherTo) {
        return from <= otherTo + SNAP && otherFrom <= to + SNAP;
    }

    /** The smallest move that puts either edge on one of its targets, or 0 when none is within a snap. */
    private static float shift(float low, List<Float> lowTargets, float high, List<Float> highTargets) {
        float best = 0f, distance = Float.MAX_VALUE;
        for (int side = 0; side < 2; side++) {
            float edge = side == 0 ? low : high;
            for (float target : side == 0 ? lowTargets : highTargets) {
                float move = target - edge;
                if (Math.abs(move) <= SNAP && Math.abs(move) < distance) {
                    best = move;
                    distance = Math.abs(move);
                }
            }
        }
        return best;
    }

    static float clamp(float value, float min, float max) {
        return max < min ? min : Math.max(min, Math.min(max, value));
    }
}
