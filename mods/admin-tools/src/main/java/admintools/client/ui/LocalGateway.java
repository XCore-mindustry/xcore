package admintools.client.ui;

import arc.Core;
import arc.scene.Element;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.layout.Table;
import arc.struct.ObjectMap;
import arc.util.Log;
import mindustry.ui.builder.MenuResult;
import mindustry.ui.builder.UiBuilder;
import mindustry.ui.builder.UiTreeBuilder;
import org.xcore.ui.LocalizerResolver;
import org.xcore.ui.runtime.ControllerContext;
import org.xcore.ui.runtime.UiController;
import org.xcore.ui.runtime.UiSession;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Consumer;

/** One Arc host and one session per open window. All calls run on the game thread. */
public final class LocalGateway<M, E> implements UiSession.DeliveryGateway, ControllerContext {
    private final Table host;
    private final UiSession<M, E> session;
    private final Runnable hideWindow;
    private final Map<Table, Fragment> fragments = new IdentityHashMap<>();
    private final Map<String, Element> elements = new HashMap<>();
    private Consumer<LocalGateway<M, E>> bind = gateway -> {};
    private boolean keepDraft;
    private boolean recovering;

    public LocalGateway(Table host, UiController<M, E> controller, M initial, Runnable hideWindow) {
        this.host = host;
        this.hideWindow = hideWindow;
        session = UiSession.start(controller, initial, this, this, LocalizerResolver.core());
    }

    /** Install native input listeners once per full build, after programmatic draft restoration. */
    public void onBuild(Consumer<LocalGateway<M, E>> bind) {
        this.bind = bind;
    }

    public Element find(String id) {
        return elements.get(id);
    }

    public UiSession<M, E> session() {
        return session;
    }

    public void resize() {
        keepDraft = true;
        try {
            session.open();
        } finally {
            keepDraft = false;
        }
    }

    @Override
    public String playerId() {
        return "local";
    }

    @Override
    public void post(Runnable action) {
        Core.app.post(() -> {
            if (session.isActive()) action.run();
        });
    }

    @Override
    public void close() {
        session.close();
    }

    /** An ordinary window was removed by its owner. A ban uses its explicit Cancel event. */
    public void dismissed() {
        session.handle(new MenuResult());
    }

    /** Invalidates every pending callback from this connection, without running a close effect. */
    public void detach() {
        if (!session.isActive()) return;
        session.detach();
        clear(host);
        hideWindow.run();
    }

    @Override
    public void hide(String playerId) {
        clear(host);
        hideWindow.run();
    }

    @Override
    public void closed(String playerId) {
        clear(host);
    }

    @Override
    public void show(String owner, long token, UiBuilder.NodeBuilder<?> tree) {
        if (!current(token)) return;
        recovering = false;
        var input = InputState.capture(host, elements, keepDraft);
        clear(host);
        build(host, token, tree);
        input.restore(host, elements);
        bind.accept(this);
    }

    @Override
    public void update(String owner, long token, String id, UiBuilder.NodeBuilder<?> body) {
        if (!current(token) || recovering) return;
        if (!(find(id) instanceof Table slot) || !slot.isDescendantOf(host)) {
            recover(token, id);
            return;
        }
        clear(slot);
        build(slot, token, body);
    }

    private boolean current(long token) {
        return session.isActive() && session.token() == token;
    }

    private void recover(long token, String id) {
        recovering = true;
        post(() -> {
            if (!current(token) || !recovering) return;
            resize();
            if (!(find(id) instanceof Table slot) || !slot.isDescendantOf(host)) {
                Log.err("[AdminTools] Missing UI slot @ after rebuild", id);
                recovering = true;
                // Keep the actual close control available, including Cancel on moderation forms.
                mindustry.Vars.ui.showErrorMessage(Core.bundle.get("error"));
            }
        });
    }

    private void build(Table target, long token, UiBuilder.NodeBuilder<?> body) {
        var fragment = new Fragment();
        fragments.put(target, fragment);
        var built = UiTreeBuilder.build(target, body, result -> {
            if (current(token) && !recovering && fragments.get(target) == fragment
                    && target.isDescendantOf(host)) {
                session.handle(result);
            }
        });
        fragment.ids = built.idElements;
        target.forEach(element -> {
            if (element instanceof ScrollPane pane) pane.setScrollingDisabled(true, false);
            if (element.name != null && fragment.ids.containsKey(element.name)) {
                if (fragment.ids.get(element.name) != element || elements.put(element.name, element) != null) {
                    throw new IllegalArgumentException("Duplicate UI id " + element.name);
                }
            }
        });
        target.invalidateHierarchy();
    }

    private void clear(Table target) {
        if (target.getScene() != null) target.getScene().unfocus(target);
        target.forEach(Element::clearListeners);
        fragments.keySet().removeIf(root -> root.isDescendantOf(target));
        // UiTreeBuilder collects form values from the original build's map even after a patch.
        // Leave the slot itself addressable and remove every replaced descendant from its owner.
        elements.entrySet().removeIf(entry -> {
            Element element = entry.getValue();
            if (element == target || (target != host && !element.isDescendantOf(target))) return false;
            for (Fragment owner : fragments.values()) owner.ids.remove(entry.getKey());
            return true;
        });
        target.clearChildren();
    }

    private static final class Fragment {
        ObjectMap<String, Element> ids;
    }
}
