package org.xcore.plugin.ui;

import lombok.RequiredArgsConstructor;
import mindustry.ui.builder.UiBuilder;
import org.xcore.plugin.session.Session;
import org.xcore.ui.LocalizerResolver;
import org.xcore.ui.runtime.ControllerContext;
import org.xcore.ui.runtime.UiController;
import org.xcore.ui.runtime.UiSession;

import java.util.function.Consumer;
import java.util.function.IntSupplier;

/** One dialog owns the shared builder id until another takes its place. */
@RequiredArgsConstructor
final class MenuUiDelivery implements ControllerContext, UiSession.DeliveryGateway {
    private final Session session;
    private final MindustryMenuGateway gateway;
    private final IntSupplier menuId;
    private final boolean fillScreen;
    private final Consumer<Session> onClosed;
    private UiSession<?, ?> owner;

    <M, E> UiSession<M, E> open(UiController<M, E> controller, M model, LocalizerResolver resolver) {
        var dialog = UiSession.start(controller, model, this, this, resolver);
        owner = dialog;
        session.setActiveUiSession(dialog);
        dialog.open();
        return dialog;
    }

    @Override
    public void post(Runnable action) {
        arc.Core.app.post(action);
    }

    @Override
    public String playerId() {
        return session.player.uuid();
    }

    @Override
    public void show(String playerId, long token, UiBuilder.NodeBuilder<?> ui) {
        if (session.activeUiSession() != owner) return;
        gateway.menuBuilder(session.player, menuId.getAsInt(), token, null, false, true, fillScreen, ui);
    }

    @Override
    public void update(String playerId, long token, String elementId, UiBuilder.NodeBuilder<?> ui) {
        if (session.activeUiSession() != owner) return;
        gateway.menuBuilderUpdate(session.player, menuId.getAsInt(), elementId, ui);
    }

    @Override
    public void hide(String playerId) {
        close();
    }

    @Override
    public void close() {
        finish(true);
    }

    @Override
    public void closed(String playerId) {
        session.setHome(null);
        finish(false);
    }

    private void finish(boolean hide) {
        if (session.activeUiSession() != owner) return;
        if (hide) gateway.hideMenuBuilder(session.player, menuId.getAsInt());
        session.clearActiveUiSession();
        onClosed.accept(session);
    }
}
