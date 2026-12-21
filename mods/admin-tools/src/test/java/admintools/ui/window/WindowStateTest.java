package admintools.ui.window;

import admintools.ui.window.WindowLayout.Area;
import org.junit.jupiter.api.Test;

import static admintools.ui.window.WindowLayout.MARGIN;
import static admintools.ui.window.WindowLayoutTest.HEADER;
import static admintools.ui.window.WindowLayoutTest.SCREEN;
import static admintools.ui.window.WindowLayoutTest.SPEC;
import static org.junit.jupiter.api.Assertions.*;

class WindowStateTest {
    @Test
    void aWindowByAnEdgeStaysByItAfterARotation() {
        var right = new WindowLayout(SCREEN.width() - MARGIN - 400f, 700f, 400f, 300f, false);
        var state = WindowState.of(right, true, SCREEN, HEADER);
        var portrait = new Area(800f, 1200f);
        var turned = state.resolve(portrait, SPEC, HEADER);
        assertEquals(portrait.width() - MARGIN, turned.right(), 0.01f);
        var back = state.resolve(SCREEN, SPEC, HEADER);
        assertEquals(right, back);
    }

    @Test
    void aSmallScreenShrinksTheWindowAndALargerOneGivesTheSizeBack() {
        var state = WindowState.of(new WindowLayout(100f, 700f, 580f, 500f, false), true, SCREEN, HEADER);
        var phone = new Area(360f, 640f);
        assertEquals(360f - 2 * MARGIN, state.resolve(phone, SPEC, HEADER).width());
        assertEquals(580f, state.resolve(SCREEN, SPEC, HEADER).width());
    }

    @Test
    void movingKeepsTheChosenSizeAndResizingReplacesIt() {
        var state = WindowState.of(new WindowLayout(100f, 700f, 580f, 500f, false), true, SCREEN, HEADER);
        var phone = new Area(360f, 640f);
        var small = state.resolve(phone, SPEC, HEADER);
        assertEquals(580f, state.at(small.moved(0f, -20f), phone, HEADER).width());
        assertEquals(small.width(), state.sized(small, phone, HEADER).width());
    }

    @Test
    void anAxisTheWindowFillsKeepsItsShare() {
        var right = new WindowLayout(SCREEN.width() - MARGIN - 400f, 700f, 400f, 300f, false);
        var state = WindowState.of(right, true, SCREEN, HEADER);
        var narrow = new Area(360f, 800f);
        var fitted = state.resolve(narrow, SPEC, HEADER);
        var moved = state.at(fitted.moved(0f, -20f), narrow, HEADER).collapsed(true).at(fitted, narrow, HEADER);
        assertEquals(1f, moved.x(), "a full-width window says nothing about left or right");
        assertEquals(SCREEN.width() - MARGIN, moved.resolve(SCREEN, SPEC, HEADER).right(), 0.01f);
    }

    @Test
    void collapsedAndOpenSurviveAFullCycle() {
        var layout = new WindowLayout(300f, 600f, 400f, 300f, true);
        var state = WindowState.of(layout, true, SCREEN, HEADER);
        var decoded = WindowState.decode(state.encode());
        assertEquals(state, decoded);
        assertTrue(decoded.open());
        assertTrue(decoded.collapsed());
        assertEquals(layout, decoded.resolve(SCREEN, SPEC, HEADER));
    }

    @Test
    void damagedValuesAreIgnored() {
        for (String text : new String[]{null, "", "2;0.5;0.5;400;300;1;0", "1;0.5;0.5;400;300;1", "1;x;0.5;400;300;1;0",
                "1;0.5;0.5;-4;300;1;0", "1;0.5;0.5;400;NaN;1;0", "1;0.5;0.5;400;300;yes;0"}) {
            assertNull(WindowState.decode(text), String.valueOf(text));
        }
        var clamped = WindowState.decode("1;7;-3;400;300;0;0");
        assertEquals(1f, clamped.x());
        assertEquals(0f, clamped.y());
    }
}
