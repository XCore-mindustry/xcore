package org.xcore.plugin.ui.menu.main;

import lombok.RequiredArgsConstructor;
import mindustry.ui.builder.MenuResult;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.ui.menu.main.MainModel.Page;
import org.xcore.ui.VNode;
import org.xcore.ui.kit.Screen;
import org.xcore.ui.runtime.ActionRouter;
import org.xcore.ui.runtime.ControllerContext;
import org.xcore.ui.runtime.UiController;
import org.xcore.ui.runtime.UpdateResult;

import java.util.Arrays;

/** The {@code /main} dialog and, as its second page, {@code /information}. */
@RequiredArgsConstructor
final class MainUiController implements UiController<MainModel, MainUiController.MainEvent> {

    private final MainMenu menu;
    private final Session session;
    private final MainView view;

    sealed interface MainEvent {
        record Open(Destination destination) implements MainEvent {}
        record OpenLink(int index) implements MainEvent {}
        record ShowMenu() implements MainEvent {}
        /** Storage answered: how much is new behind the rows of the viewer's own card. */
        record News(int unread, int requests) implements MainEvent {}
    }

    @Override
    public UpdateResult<MainModel> update(MainModel model, MainEvent event, ControllerContext context) {
        return switch (event) {
            case MainEvent.Open(Destination destination) -> {
                // What a button names is the client's word: only what this server lists is opened.
                if (!model.destinations().contains(destination)) yield UpdateResult.of(model);
                if (destination == Destination.ABOUT) yield UpdateResult.rerender(model.on(Page.ABOUT));
                yield UpdateResult.of(model).effect(dialog -> menu.go(session, destination));
            }
            case MainEvent.OpenLink(int index) -> index < 0 || index >= model.links().size() ? UpdateResult.of(model)
                    : UpdateResult.of(model).effect(dialog -> menu.openLink(session, model.links().get(index)));
            case MainEvent.ShowMenu() -> UpdateResult.rerender(model.on(Page.MENU));
            case MainEvent.News(int unread, int requests) -> {
                MainModel known = model.withNews(unread, requests);
                yield known.equals(model) || model.page() != Page.MENU ? UpdateResult.of(known)
                        : UpdateResult.patch(known, Screen.slots(MainView.SLOT_YOU));
            }
        };
    }

    private static final ActionRouter<MainEvent> ACTIONS = ActionRouter.<MainEvent>create()
            .on("action:menu", MainEvent.ShowMenu::new)
            .prefix("action:open:", name -> Arrays.stream(Destination.values())
                    .filter(d -> d.name().equals(name)).findFirst().map(MainEvent.Open::new).orElse(null))
            .prefixInt("action:link:", MainEvent.OpenLink::new);

    @Override
    public MainEvent parseEvent(MenuResult result) {
        return ACTIONS.parse(result);
    }

    @Override
    public VNode render(MainModel model) {
        return Screen.each(screen -> view.window(model, screen));
    }
}
