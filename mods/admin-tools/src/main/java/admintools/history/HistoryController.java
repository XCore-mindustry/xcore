package admintools.history;

import admintools.client.ui.PanelSize;
import mindustry.ui.builder.MenuResult;
import org.xcore.ui.VNode;
import org.xcore.ui.runtime.ControllerContext;
import org.xcore.ui.runtime.RenderContext;
import org.xcore.ui.runtime.SlotKey;
import org.xcore.ui.runtime.UiController;
import org.xcore.ui.runtime.UpdateResult;

import java.util.function.IntConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

final class HistoryController implements UiController<HistoryModel, HistoryController.Event> {
    static final SlotKey<?> RESULTS = SlotKey.of("history/results");
    static final SlotKey<?> ROWS = RESULTS.child("rows");
    private final Supplier<PanelSize> size;
    private final Runnable more;
    private final IntConsumer copy, rollback;
    private final BooleanSupplier available;

    sealed interface Event {}
    record Search(String query) implements Event {}
    record Sort(HistoryModel.Sort by) implements Event {}
    record Select(long id) implements Event {}
    record Refresh(HistoryTransport.Snapshot data) implements Event {}
    enum Action implements Event { NEXT, PREVIOUS, MORE, NEXT_PART, PREVIOUS_PART, COPY_PID, ROLLBACK }

    HistoryController(Supplier<PanelSize> size, Runnable more, IntConsumer copy,
                      BooleanSupplier available, IntConsumer rollback) {
        this.available = available;
        this.rollback = rollback;
        this.size = size;
        this.more = more;
        this.copy = copy;
    }

    @Override
    public Event parseEvent(MenuResult result) {
        if (result.result.startsWith("history.select.")) {
            try {
                return new Select(Long.parseLong(result.result.substring("history.select.".length())));
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return switch (result.result) {
            case "history.previous" -> Action.PREVIOUS;
            case "history.next" -> Action.NEXT;
            case "history.more" -> Action.MORE;
            case "history.rollback" -> Action.ROLLBACK;
            case "history.copy" -> Action.COPY_PID;
            case "history.part.previous" -> Action.PREVIOUS_PART;
            case "history.part.next" -> Action.NEXT_PART;
            case "history.sort.PLAYER" -> new Sort(HistoryModel.Sort.PLAYER);
            case "history.sort.TIME" -> new Sort(HistoryModel.Sort.TIME);
            case "history.sort.CONFIG" -> new Sort(HistoryModel.Sort.CONFIG);
            default -> null;
        };
    }

    @Override
    public UpdateResult<HistoryModel> update(HistoryModel model, Event event, ControllerContext context) {
        if (event == Action.MORE) {
            var stay = UpdateResult.of(model);
            return model.data().more() ? stay.effect(d -> more.run()) : stay;
        }
        if (event == Action.COPY_PID || event == Action.ROLLBACK) {
            var stay = UpdateResult.of(model);
            int pid = model.visible().stream().filter(row -> row.id() == model.selected())
                    .mapToInt(HistoryRow::pid).findFirst().orElse(HistoryRow.NO_PID);
            if (pid == HistoryRow.NO_PID) return stay;
            if (event == Action.ROLLBACK) return available.getAsBoolean()
                    ? stay.effect(d -> rollback.accept(pid)) : stay;
            return stay.effect(d -> copy.accept(pid));
        }
        if (event instanceof Select select) return UpdateResult.patch(model.toggle(select.id()), ROWS);
        if (event == Action.PREVIOUS_PART) return UpdateResult.patch(model.detail(-1), ROWS);
        if (event == Action.NEXT_PART) return UpdateResult.patch(model.detail(1), ROWS);
        HistoryModel next;
        if (event instanceof Search search) next = model.search(search.query());
        else if (event instanceof Sort sort) next = model.order(sort.by());
        else if (event instanceof Refresh refresh) next = model.refresh(refresh.data());
        else next = model.move(event == Action.PREVIOUS ? -1 : 1);
        return next == model ? UpdateResult.of(model) : UpdateResult.patch(next, RESULTS);
    }

    @Override
    public VNode render(HistoryModel model, RenderContext ctx) {
        return HistoryView.render(model, size.get(), ctx, available.getAsBoolean());
    }
}
