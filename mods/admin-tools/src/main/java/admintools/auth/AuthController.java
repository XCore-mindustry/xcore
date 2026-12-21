package admintools.auth;

import admintools.auth.AuthSnapshot.Mode;
import mindustry.ui.builder.MenuResult;
import org.xcore.ui.VNode;
import org.xcore.ui.kit.Screen;
import org.xcore.ui.runtime.ControllerContext;
import org.xcore.ui.runtime.RenderContext;
import org.xcore.ui.runtime.SlotKey;
import org.xcore.ui.runtime.UiController;
import org.xcore.ui.runtime.UpdateResult;

import java.util.function.Consumer;
import java.util.function.Supplier;

final class AuthController implements UiController<AuthSnapshot, AuthController.Event> {
    static final SlotKey<?> TIMER = SlotKey.of("auth/timer");
    static final SlotKey<?> FEEDBACK = SlotKey.of("auth/feedback");
    private final AuthManager auth;
    private final Supplier<String> takePassword;
    private final Consumer<String> copy;
    private final Supplier<Screen> screen;

    sealed interface Event {}
    enum Action implements Event { CLOSE, REFRESH, REQUEST, CANCEL_LINK, COPY, LOGOUT }
    record Login(boolean remember, boolean auto) implements Event {}
    record Changed(AuthSnapshot state) implements Event {}

    AuthController(AuthManager auth, Supplier<String> takePassword, Consumer<String> copy, Supplier<Screen> screen) {
        this.auth = auth;
        this.takePassword = takePassword;
        this.copy = copy;
        this.screen = screen;
    }

    @Override
    public Event parseEvent(MenuResult result) {
        return switch (result.result) {
            case "auth.close" -> Action.CLOSE;
            case "auth.refresh" -> Action.REFRESH;
            case "auth.request" -> Action.REQUEST;
            case "auth.cancel" -> Action.CANCEL_LINK;
            case "auth.copy" -> Action.COPY;
            case "auth.logout" -> Action.LOGOUT;
            case "auth.login" -> new Login(result.getBool("auth.remember"), result.getBool("auth.auto"));
            default -> null;
        };
    }

    @Override
    public UpdateResult<AuthSnapshot> update(AuthSnapshot state, Event event, ControllerContext context) {
        var stay = UpdateResult.of(state);
        if (event instanceof Changed changed) {
            var next = changed.state;
            if (state.equals(next)) return stay;
            if (state.mode() != Mode.ADMIN && next.mode() == Mode.ADMIN) return UpdateResult.close(next);
            if (state.mode() == Mode.CODE && next.mode() == Mode.CODE && state.linkCode().equals(next.linkCode())) {
                return UpdateResult.patch(next, TIMER);
            }
            if (state.mode() == Mode.LOGIN && next.mode() == Mode.LOGIN && state.username().equals(next.username())
                    && state.passwordSet() == next.passwordSet()) {
                return UpdateResult.patch(next, FEEDBACK);
            }
            return UpdateResult.rerender(next);
        }
        if (event instanceof Login login && state.mode() == Mode.LOGIN) {
            return stay.effect(d -> auth.login(takePassword.get(), login.remember, login.auto));
        }
        if (event == Action.CLOSE) return UpdateResult.close(state);
        if (event == Action.REFRESH) return stay.effect(d -> auth.requestStatus());
        if (event == Action.REQUEST) return stay.effect(d -> auth.requestLink());
        if (event == Action.CANCEL_LINK) return stay.effect(d -> auth.cancelLink());
        if (event == Action.COPY && state.mode() == Mode.CODE) {
            return stay.effect(d -> {
                auth.catchUp();
                if (auth.mode() == Mode.CODE) copy.accept("/link " + state.linkCode());
            });
        }
        if (event == Action.LOGOUT && state.mode() == Mode.ADMIN) {
            return UpdateResult.close(state).effect(d -> auth.logout());
        }
        return stay;
    }

    @Override
    public VNode render(AuthSnapshot model, RenderContext context) {
        return AuthView.render(model, screen.get(), context);
    }
}
