package org.xcore.plugin.command.controller.client;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.incendo.cloud.annotations.Argument;
import org.incendo.cloud.annotations.Command;
import org.incendo.cloud.annotations.Default;
import org.xcore.plugin.cloud.XCoreSender;
import org.xcore.plugin.command.controller.CloudClientController;
import org.xcore.plugin.ui.menu.EventMenu;

@Singleton
@RequiredArgsConstructor
public class EventController implements CloudClientController {

    private final EventMenu menu;

    @Command("event")
    public void event(XCoreSender sender) {
        menu.main(menu.getUuid(sender));
    }

    @Command("events [page]")
    public void events(XCoreSender sender, @Argument("page") @Default("1") int page) {
        menu.events(menu.getUuid(sender), page);
    }
}
