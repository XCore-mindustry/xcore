package org.xcore.plugin.command.controller.client;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.incendo.cloud.annotation.specifier.Greedy;
import org.incendo.cloud.annotations.Argument;
import org.incendo.cloud.annotations.Command;
import org.xcore.plugin.cloud.XCoreSender;
import org.xcore.plugin.cloud.annotation.RequiresMuteCheck;
import org.xcore.plugin.command.controller.CloudClientController;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.database.repository.PrivateMessageRepository;
import org.xcore.plugin.service.PrivateMessageService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.ui.menu.MessageMenu;

import static com.ospx.flubundle.Bundle.args;

@Singleton
public class PrivateMessageController implements CloudClientController {

    private final SessionService sessionService;
    private final PrivateMessageService privateMessageService;
    private final MessageMenu messageMenu;
    private final PrivateMessageRepository privateMessageRepository;
    private final Async async;

    @Inject
    public PrivateMessageController(SessionService sessionService,
                                    PrivateMessageService privateMessageService,
                                    MessageMenu messageMenu,
                                    PrivateMessageRepository privateMessageRepository,
                                    Async async) {
        this.sessionService = sessionService;
        this.privateMessageService = privateMessageService;
        this.messageMenu = messageMenu;
        this.privateMessageRepository = privateMessageRepository;
        this.async = async;
    }

    @RequiresMuteCheck
    @Command("msg <target> <message>")
    public void msg(XCoreSender sender,
                    @Argument("target") String target,
                    @Argument("message") @Greedy String message) {
        Session session = resolveSession(sender, sessionService);
        if (session == null || session.data == null) return;

        privateMessageService.sendByTarget(session, target, message);
    }

    @RequiresMuteCheck
    @Command("reply <message>")
    public void reply(XCoreSender sender, @Argument("message") @Greedy String message) {
        Session session = resolveSession(sender, sessionService);
        if (session == null || session.data == null) {
            return;
        }

        privateMessageService.reply(session, message);
    }

    @Command("inbox")
    public void inbox(XCoreSender sender) {
        messageMenu.inbox(sender.player().uuid(), 1);
    }

    @Command("inbox unread")
    public void unread(XCoreSender sender) {
        Session session = resolveSession(sender, sessionService);
        if (session == null || session.data == null) {
            return;
        }

        async.onMainForPlayer(sender.player(), privateMessageRepository.countUnreadAsync(session.data.uuid),
                (player, unread) -> session.locale().send("private-message-unread-count", args("count", unread)));
    }

    @Command("inbox blocked")
    public void blocked(XCoreSender sender) {
        messageMenu.blocked(sender.player().uuid(), 1);
    }

    @Command("inbox block <id>")
    public void block(XCoreSender sender, @Argument("id") int id) {
        Session session = resolveSession(sender, sessionService);
        if (session == null || session.data == null) {
            return;
        }

        String uuid = sender.player().uuid();
        privateMessageService.block(session, id).thenAccept(changed -> {
            if (changed) messageMenu.blocked(uuid, 1);
        });
    }

    @Command("inbox unblock <id>")
    public void unblock(XCoreSender sender, @Argument("id") int id) {
        Session session = resolveSession(sender, sessionService);
        if (session == null || session.data == null) {
            return;
        }

        String uuid = sender.player().uuid();
        privateMessageService.unblock(session, id).thenAccept(changed -> {
            if (changed) messageMenu.blocked(uuid, 1);
        });
    }
}
