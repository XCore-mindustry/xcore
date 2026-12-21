package admintools.ui.window;

import admintools.ui.window.WindowLayout.Area;
import admintools.ui.window.WindowLayout.Box;
import org.junit.jupiter.api.Test;
import org.xcore.ui.kit.Accent;

import java.util.List;

import static admintools.ui.window.WindowLayout.GAP;
import static admintools.ui.window.WindowLayout.MARGIN;
import static org.junit.jupiter.api.Assertions.*;

class WindowLayoutTest {
    static final WindowSpec SPEC = WindowSpec.of("test", "Test", null, Accent.TEAL, 400f, 300f);
    static final Area SCREEN = new Area(1200f, 800f);
    static final float HEADER = 50f;

    @Test
    void newWindowsOpenCenteredAndCascaded() {
        var first = WindowLayout.initial(SPEC, SCREEN, 0, HEADER);
        assertEquals(400f, first.left());
        assertEquals(550f, first.top());
        var second = WindowLayout.initial(SPEC, SCREEN, 1, HEADER);
        assertEquals(first.left() + WindowLayout.CASCADE, second.left());
        assertEquals(first.top() - WindowLayout.CASCADE, second.top());
    }

    @Test
    void collapsingKeepsTheTitleBarAndExpandingStaysOnScreen() {
        var low = new WindowLayout(100f, 120f, 400f, 300f, true).fit(SCREEN, SPEC, HEADER);
        assertEquals(120f, low.top(), "a collapsed window only needs room for its header");
        assertEquals(70f, low.bottom(HEADER));
        var expanded = low.collapsed(false).fit(SCREEN, SPEC, HEADER);
        assertEquals(MARGIN, expanded.bottom(HEADER), "an expanded window moves up rather than leave the screen");
        assertEquals(MARGIN + 300f, expanded.top());
    }

    @Test
    void theGripResizesFromTheBottomRightAndRespectsTheMinimum() {
        var layout = new WindowLayout(100f, 700f, 400f, 300f, false);
        var larger = layout.resized(50f, -40f, SPEC);
        assertEquals(700f, larger.top(), "the title bar does not move");
        assertEquals(450f, larger.width());
        assertEquals(340f, larger.height());
        var tiny = layout.resized(-1000f, 1000f, SPEC);
        assertEquals(SPEC.minWidth(), tiny.width());
        assertEquals(SPEC.minHeight(), tiny.height());
    }

    @Test
    void aWindowLargerThanTheScreenShrinksToIt() {
        var phone = new Area(360f, 640f);
        var layout = new WindowLayout(-50f, 900f, 580f, 900f, false).fit(phone, SPEC, HEADER);
        assertEquals(360f - 2 * MARGIN, layout.width());
        assertEquals(640f - 2 * MARGIN, layout.height());
        assertEquals(MARGIN, layout.left());
        assertEquals(640f - MARGIN, layout.top());
    }

    @Test
    void edgesSnapToTheScreenMarginAndToNeighbours() {
        var nearEdge = new WindowLayout(MARGIN + 7f, 500f, 400f, 300f, false);
        assertEquals(MARGIN, nearEdge.snapped(SCREEN, List.of(), HEADER).left());

        var other = new Box(600f, 200f, 900f, 520f);
        var beside = new WindowLayout(150f, 514f, 440f, 300f, false);
        var snapped = beside.snapped(SCREEN, List.of(other), HEADER);
        assertEquals(other.left() - GAP, snapped.right(), "the right edge goes beside the neighbour");
        assertEquals(other.top(), snapped.top(), "and the tops line up");

        var far = new WindowLayout(100f, 500f, 300f, 300f, false);
        assertEquals(far, far.snapped(SCREEN, List.of(other), HEADER), "nothing within a snap, nothing moves");
    }

    @Test
    void aWindowAboveOrBelowDoesNotPullSideways() {
        var other = new Box(600f, 100f, 900f, 200f);
        var above = new WindowLayout(150f, 700f, 440f, 300f, false);
        assertEquals(above.left(), above.snapped(SCREEN, List.of(other), HEADER).left());
    }
}
