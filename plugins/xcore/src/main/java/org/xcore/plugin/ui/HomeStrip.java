package org.xcore.plugin.ui;

import lombok.RequiredArgsConstructor;
import mindustry.gen.Iconc;
import mindustry.ui.builder.MenuResult;
import org.xcore.plugin.session.Session;
import org.xcore.ui.Text;
import org.xcore.ui.Ui;
import org.xcore.ui.VNode;
import org.xcore.ui.kit.Kit;
import org.xcore.ui.kit.TextWidth;
import org.xcore.ui.runtime.ControllerContext;
import org.xcore.ui.runtime.RenderContext;
import org.xcore.ui.runtime.UiController;
import org.xcore.ui.runtime.UpdateResult;

import static org.xcore.plugin.ui.kit.Texts.t;

/**
 * A menu reached from the main one, with the way back to it above the window. The menu knows
 * nothing of it: {@link MenuBuilderDialogs} takes the press.
 */
@RequiredArgsConstructor
final class HomeStrip<M, E> implements UiController<M, E> {

    static final String ACTION = "home";

    private final UiController<M, E> menu;
    private final Session session;

    /** {@code window} with the way back above it. */
    static VNode over(VNode window, Session session) {
        String label = "[lightgray]" + Iconc.left + "[] " + t(session, "main-menu-title");
        return Ui.table(page -> {
            page.button(Text.raw(label), ACTION, b -> b.style("flatBordert").layout(l -> l.align("left")
                    .width(TextWidth.of(label) + 2f * Kit.BUTTON_INSET).height(Kit.BUTTON_HEIGHT).padBottom(Kit.TAB_GAP))).row();
            page.add(window);
        });
    }

    @Override
    public UpdateResult<M> update(M model, E event, ControllerContext context) {
        return menu.update(model, event, context);
    }

    @Override
    public VNode render(M model, RenderContext context) {
        return over(menu.render(model, context), session);
    }

    @Override
    public void closed(M model) {
        menu.closed(model);
    }

    @Override
    public E parseEvent(MenuResult result) {
        return menu.parseEvent(result);
    }
}
