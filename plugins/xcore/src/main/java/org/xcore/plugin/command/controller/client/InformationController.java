package org.xcore.plugin.command.controller.client;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.incendo.cloud.annotations.Command;
import org.xcore.plugin.cloud.XCoreSender;
import org.xcore.plugin.command.controller.CloudClientController;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.ui.menu.main.MainMenu;

@Singleton
@RequiredArgsConstructor
public class InformationController implements CloudClientController {

    private final MainMenu menu;
    private final SessionService sessions;

    @Command("main|xcore|m")
    public void mainXCore(XCoreSender sender) {
        menu.open(resolveSession(sender, sessions));
    }

    @Command("information|info")
    public void information(XCoreSender sender) {
        menu.about(resolveSession(sender, sessions));
    }
}
