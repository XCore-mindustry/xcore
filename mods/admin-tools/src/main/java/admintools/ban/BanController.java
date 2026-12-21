package admintools.ban;

import admintools.ban.BanModel.Draft;
import mindustry.ui.builder.MenuResult;
import org.xcore.ui.VNode;
import org.xcore.ui.kit.Screen;
import org.xcore.ui.runtime.ControllerContext;
import org.xcore.ui.runtime.RenderContext;
import org.xcore.ui.runtime.SlotKey;
import org.xcore.ui.runtime.UiController;
import org.xcore.ui.runtime.UpdateResult;

import java.util.Locale;
import java.util.function.Function;
import java.util.function.Supplier;

public final class BanController implements UiController<BanModel, BanController.Event> {
    static final SlotKey<?> FEEDBACK = SlotKey.of("ban/feedback");
    static final SlotKey<?> REASONS = SlotKey.of("ban/reasons");
    static final SlotKey<?> DURATIONS = SlotKey.of("ban/durations");
    private final BanTransport transport;
    private final Function<String, String> reason;
    private final Supplier<Screen> screen;

    public sealed interface Event {}
    public enum Cancel implements Event { INSTANCE }
    record Edit(Draft draft) implements Event {}
    record Preset(Draft draft, String reason, String duration) implements Event {}
    record Submit(Draft draft) implements Event {}

    public BanController(BanTransport transport, Function<String, String> reason, Supplier<Screen> screen) {
        this.transport = transport;
        this.reason = reason;
        this.screen = screen;
    }

    @Override
    public Event parseEvent(MenuResult result) {
        if (result.is("ban.cancel")) return Cancel.INSTANCE;
        String text = result.getString("ban.reason");
        String time = result.getString("ban.duration");
        // The rollback box is absent when the server cannot roll back.
        var draft = text != null && time != null
                ? new Draft(text, time, Boolean.TRUE.equals(result.values.get("ban.rollback"))) : null;
        if (result.is("ban.submit")) return new Submit(draft);
        for (String id : BanModel.REASONS) {
            if (result.is("reason." + id)) return new Preset(draft, reason.apply(id), null);
        }
        for (String value : BanModel.DURATIONS) {
            if (result.is("duration." + value)) return new Preset(draft, null, value);
        }
        return null;
    }

    @Override
    public UpdateResult<BanModel> update(BanModel model, Event event, ControllerContext context) {
        if (event == Cancel.INSTANCE) {
            return UpdateResult.close(model).effect(d -> transport.cancel(model.target()));
        }
        if (event instanceof Edit edit) {
            var next = model.with(edit.draft, model.message());
            if (BanModel.REASONS.stream().map(reason).anyMatch(v -> changed(v, model.draft().reason(), edit.draft.reason()))) {
                return UpdateResult.patch(next, REASONS);
            }
            if (BanModel.DURATIONS.stream().anyMatch(v -> changed(v, model.draft().duration(), edit.draft.duration()))) {
                return UpdateResult.patch(next, DURATIONS);
            }
            return UpdateResult.of(next);
        }
        if (event instanceof Preset preset) {
            // A refreshed options slot has its own build context. Edit keeps the live form in sync.
            Draft old = preset.draft == null ? model.draft() : preset.draft;
            var draft = new Draft(preset.reason == null ? old.reason() : preset.reason,
                    preset.duration == null ? old.duration() : preset.duration, old.rollback());
            return UpdateResult.rerender(model.with(draft, null));
        }
        Draft draft = ((Submit) event).draft;
        if (draft == null) return error(model, model.draft(), "admintools.ban.incomplete");
        String duration = draft.duration().trim().toLowerCase(Locale.ROOT);
        if (!BanDuration.valid(duration)) return error(model, draft, "admintools.ban.invalid_duration");
        String text = draft.reason().trim();
        var valid = new Draft(text.isEmpty() ? reason.apply("1") : text, duration,
                draft.rollback() && model.rollbackOffered());
        return UpdateResult.close(model.with(valid, null))
                .effect(d -> transport.submit(model.target(), valid));
    }

    private static boolean changed(String value, String before, String after) {
        return value.equals(before) != value.equals(after);
    }

    private static UpdateResult<BanModel> error(BanModel model, Draft draft, String error) {
        return UpdateResult.patch(model.with(draft, error), FEEDBACK);
    }

    @Override
    public VNode render(BanModel model, RenderContext context) {
        return BanView.render(model, screen.get(), context);
    }
}
