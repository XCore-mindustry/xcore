package admintools.client.ui;

import arc.graphics.Color;
import arc.scene.style.Drawable;
import arc.scene.style.TextureRegionDrawable;
import arc.scene.ui.ImageButton.ImageButtonStyle;
import mindustry.gen.Tex;
import mindustry.ui.Styles;
import org.xcore.ui.kit.Accent;
import org.xcore.ui.kit.Kit;

/** The Kit's colours as Arc drawables, for the parts of the mod that are not xcore-ui trees. Load after Styles. */
public final class Skin {
    /** A square glyph button like the Kit's: black, lighter when hovered, pressed while checked. */
    public static final ImageButtonStyle GLYPH = new ImageButtonStyle(Styles.flati) {{
        checked = Styles.flatDown;
        imageUpColor = Color.lightGray;
        imageOverColor = Color.white;
        imageCheckedColor = color(Accent.GOLD.color());
    }};

    private Skin() {}

    public static Color color(String hex) {
        return Color.valueOf(hex);
    }

    /** A flat strip, as Kit.band draws it. */
    public static Drawable band(String hex) {
        return ((TextureRegionDrawable) Tex.whiteui).tint(color(hex));
    }

    public static Drawable header() {
        return band(Kit.HEADER);
    }

    public static Drawable window() {
        // Plugin menus sit on a dimmed dialog; these windows overlap each other, so the frame is opaque.
        return Tex.paneSolid;
    }
}
