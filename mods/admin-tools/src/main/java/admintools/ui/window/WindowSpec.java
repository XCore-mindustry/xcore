package admintools.ui.window;

import arc.scene.style.Drawable;
import org.xcore.ui.kit.Accent;

/**
 * Immutable specification for an AdminTools window.
 */
public record WindowSpec(
    String id,
    String title,
    Drawable icon,
    Accent accent,
    float defaultWidth,
    float defaultHeight,
    float minWidth,
    float minHeight,
    boolean resizable,
    boolean collapsible
) {
    public static WindowSpec of(String id, String title, Drawable icon, Accent accent, float width, float height) {
        return new WindowSpec(id, title, icon, accent, width, height, Math.min(width, 240f), Math.min(height, 160f),
                true, true);
    }
}
