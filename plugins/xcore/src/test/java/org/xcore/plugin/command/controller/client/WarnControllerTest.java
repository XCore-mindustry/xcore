package org.xcore.plugin.command.controller.client;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.cloud.XCoreSender;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.DeferredStorageExecutor;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.model.WarnData;
import org.xcore.plugin.permission.Actor;
import org.xcore.plugin.permission.RolesWorld;
import org.xcore.plugin.permission.TargetHierarchy;
import org.xcore.plugin.service.FindService;
import org.xcore.plugin.service.moderation.ModerationResult;
import org.xcore.plugin.service.moderation.warn.IssuedWarn;
import org.xcore.plugin.service.moderation.warn.RevokedWarn;
import org.xcore.plugin.service.moderation.warn.WarnEscalation;
import org.xcore.plugin.service.moderation.warn.WarnLadder;
import org.xcore.plugin.service.moderation.warn.WarnService;
import org.xcore.plugin.session.Session;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static java.util.concurrent.CompletableFuture.completedFuture;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class WarnControllerTest {
    private final RolesWorld world = new RolesWorld();
    private final DeferredStorageExecutor storage = new DeferredStorageExecutor();
    private final WarnService warns = mock(WarnService.class);
    private final FindService find = mock(FindService.class);
    private final Localization locale = mock(Localization.class);
    private final XCoreSender sender = mock(XCoreSender.class);
    private final WarnData warn = WarnData.builder().uuid("player").name("Player").adminName("admin").warnId(12)
            .reason("spam").expireDate(Instant.now().plusSeconds(60)).build();
    private WarnController controller;

    @BeforeEach
    void setUp() {
        world.grants.addRole(RolesWorld.data("admin"), "admin", null, null, "r", Actor.LOCAL_CONSOLE);
        world.grants.addRole(RolesWorld.data("other-admin"), "admin", null, null, "r", Actor.LOCAL_CONSOLE);
        var async = new Async(storage.executor(), world.main::execute);
        var hierarchy = new TargetHierarchy(world.permissions, world.grants, world.sessionService, async);
        controller = new WarnController(warns, new SanctionCommands(find, world.sessionService, hierarchy, async),
                world.sessionService, world.permissions, hierarchy, async);
        when(find.resolvePlayerDataAsync("name")).thenReturn(completedFuture(RolesWorld.data("player")));
        when(warns.active(any())).thenReturn(completedFuture(List.of(warn)));
    }

    @Test
    void aWarnIsConfirmedWithWhatTheLadderDid() {
        asAdmin();
        var escalation = new WarnEscalation(WarnLadder.Punishment.MUTE, WarnEscalation.Outcome.APPLIED, null);
        when(warns.warn(any(), any())).thenReturn(completedFuture(
                ModerationResult.success(new IssuedWarn(warn, 3, escalation, null, false))));

        controller.warn(sender, "name", "spam");
        settle();

        verify(locale).send("commands-warn-success", Map.of("warn", "W-12", "nickname", "Player", "active", 3));
        verify(locale).send("commands-warn-escalation", Map.of("punishment", "mute", "outcome", "applied"));
    }

    @Test
    void aPeerCanBeNeitherWarnedNorHaveAWarnTakenBack() {
        asAdmin();
        when(find.resolvePlayerDataAsync("name")).thenReturn(completedFuture(RolesWorld.data("other-admin")));
        when(warns.find(12)).thenReturn(WarnData.builder().uuid("other-admin").warnId(12).build());

        controller.warn(sender, "name", "spam");
        controller.unwarn(sender, "W-12");
        settle();

        verify(warns, never()).warn(any(), any());
        verify(warns, never()).revoke(anyInt(), any());
        verify(locale, org.mockito.Mockito.times(2)).send(eq(TargetHierarchy.DENIED_KEY), anyMap());
    }

    @Test
    void aWarnIsTakenBackByItsNumber() {
        asAdmin();
        when(warns.find(12)).thenReturn(warn);
        when(warns.revoke(eq(12), any())).thenReturn(completedFuture(ModerationResult.success(new RevokedWarn(warn, 0))));

        controller.unwarn(sender, "w12");
        settle();

        verify(locale).send("commands-unwarn-success", Map.of("warn", "W-12", "nickname", "Player", "active", 0));
    }

    @Test
    void anUnknownOrUnreadableNumberIsExplained() {
        asAdmin();
        when(warns.revoke(eq(12), any())).thenReturn(completedFuture(ModerationResult.failure(WarnService.WARN_NOT_FOUND_MESSAGE)));

        controller.unwarn(sender, "#12");
        verify(locale).send(eq("commands-unwarn-invalid"), anyMap());

        controller.unwarn(sender, "12");
        settle();
        verify(locale).send("commands-unwarn-not-found", Map.of("warn", "W-12"));
    }

    @Test
    void aPlayerReadsTheirOwnWarnsAndNobodyElses() {
        as(world.join("player"));

        controller.warns(sender, null);
        settle();
        verify(warns).active("player");
        verify(locale).send(eq("commands-warns-line"), anyMap());

        controller.warns(sender, "name");
        verify(locale).send(eq("commands-warns-own-only"), anyMap());
        verifyNoInteractions(find);
    }

    @Test
    void staffReadTheWarnsOfAPlayer() {
        asAdmin();

        controller.warns(sender, "name");
        settle();

        verify(warns).active("player");
        verify(locale).send(eq("commands-warns-header"), anyMap());
    }

    private void asAdmin() {
        Session admin = world.join("admin");
        world.staff.logIn(admin);
        as(admin);
    }

    private void as(Session session) {
        when(session.locale()).thenReturn(locale);
        when(sender.session()).thenReturn(session);
        when(sender.actor()).thenReturn(new Actor.PlayerActor(session.data.uuid, session));
    }

    private void settle() {
        for (int i = 0; i < 5; i++) {
            storage.runAll();
            world.main.runQueued();
        }
    }
}
