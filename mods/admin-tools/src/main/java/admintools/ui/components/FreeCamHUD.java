package admintools.ui.components;

import admintools.input.FreeCamController;
import admintools.client.ui.Skin;
import arc.Core;
import arc.scene.event.Touchable;
import arc.scene.ui.ImageButton;
import arc.scene.ui.layout.Table;
import mindustry.gen.Icon;
import mindustry.graphics.Pal;

/**
 * Compact floating HUD indicator showing FreeCam status with quick Recenter and Exit controls.
 */
public class FreeCamHUD extends Table {

    public FreeCamHUD() {
        touchable = Touchable.childrenOnly;

        Table pill = new Table();
        pill.background(Skin.header());
        pill.margin(4f, 10f, 4f, 4f);

        // Icon + Label
        pill.image(Icon.eye).size(18f).color(Pal.accent).padRight(6f);
        pill.label(() -> Core.bundle.get("admintools.freecam.hud_title")).color(Pal.accent).padRight(10f);

        // Recenter on player unit
        ImageButton centerBtn = new ImageButton(Icon.home, Skin.GLYPH);
        centerBtn.clicked(() -> FreeCamController.get().centerOnPlayer());
        pill.add(centerBtn).size(30f).padRight(4f);

        // Exit FreeCam
        ImageButton closeBtn = new ImageButton(Icon.cancel, Skin.GLYPH);
        closeBtn.clicked(() -> FreeCamController.get().setActive(false));
        pill.add(closeBtn).size(30f);

        add(pill);
        pack();
    }
}
