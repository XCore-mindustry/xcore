package org.xcore.plugin.command.controller.client;

import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.incendo.cloud.annotation.specifier.Greedy;
import org.incendo.cloud.annotations.Argument;
import org.incendo.cloud.annotations.Command;
import org.xcore.plugin.cloud.XCoreSender;
import org.xcore.plugin.cloud.annotation.RequiresMuteCheck;
import org.xcore.plugin.command.controller.CloudClientController;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.social.friends.FriendActions;
import org.xcore.plugin.social.friends.FriendActions.Outcome;
import org.xcore.plugin.ui.menu.friends.FriendsMenu;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.BiFunction;

import static com.ospx.flubundle.Bundle.args;

/**
 * {@code /friends} opens the friends menu; {@code /friend add|remove|accept|deny|cancel} do the
 * same without it, and {@code /join} and {@code /invite} move players between servers.
 */
@Singleton
@RequiredArgsConstructor
public class FriendController implements CloudClientController {

    private final FriendActions actions;
    private final FriendsMenu menu;
    private final Async async;

    @Command("friends|f")
    public void friends(XCoreSender sender) {
        Session session = resolveSession(sender);
        if (session != null && session.data != null) menu.open(session);
    }

    @RequiresMuteCheck
    @Command("friend add <player>")
    public void add(XCoreSender sender, @Argument("player") @Greedy String player) {
        act(sender, player, actions::request);
    }

    @Command("friend remove <player>")
    public void remove(XCoreSender sender, @Argument("player") @Greedy String player) {
        act(sender, player, actions::remove);
    }

    @Command("friend accept <player>")
    public void accept(XCoreSender sender, @Argument("player") @Greedy String player) {
        act(sender, player, actions::accept);
    }

    @Command("friend deny <player>")
    public void deny(XCoreSender sender, @Argument("player") @Greedy String player) {
        act(sender, player, actions::decline);
    }

    @Command("friend cancel <player>")
    public void cancel(XCoreSender sender, @Argument("player") @Greedy String player) {
        act(sender, player, actions::cancel);
    }

    @Command("join|follow <player>")
    public void join(XCoreSender sender, @Argument("player") @Greedy String player) {
        Session session = resolveSession(sender);
        if (session == null || session.data == null) return;
        String uuid = session.data.uuid;
        actions.resolve(player).thenCompose(friend -> actions.locate(session, friend))
                .whenComplete((located, error) -> async.main(() -> {
                    if (!live(session, uuid)) return;
                    tell(session, error != null ? new Outcome(false, "error-processing-request", args())
                            : actions.join(session, located));
                }));
    }

    @RequiresMuteCheck
    @Command("invite <player>")
    public void invite(XCoreSender sender, @Argument("player") @Greedy String player) {
        act(sender, player, actions::invite);
    }

    private void act(XCoreSender sender, String query, BiFunction<Session, PlayerData, CompletionStage<Outcome>> action) {
        Session session = resolveSession(sender);
        if (session == null || session.data == null) return;
        String uuid = session.data.uuid;
        actions.resolve(query)
                .thenCompose(target -> target == null
                        ? CompletableFuture.completedFuture(
                                new Outcome(false, "error-player-not-found", args()))
                        : action.apply(session, target))
                .whenComplete((outcome, error) -> async.main(() -> {
                    if (!live(session, uuid)) return;
                    tell(session, error != null ? new Outcome(false, "error-processing-request", args()) : outcome);
                }));
    }

    private static boolean live(Session session, String uuid) {
        return session.player != null && session.data != null && uuid.equals(session.data.uuid);
    }

    private static void tell(Session session, Outcome outcome) {
        session.locale().send(outcome.key(), outcome.args());
    }
}
