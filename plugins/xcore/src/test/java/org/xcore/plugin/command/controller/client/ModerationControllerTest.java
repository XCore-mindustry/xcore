package org.xcore.plugin.command.controller.client;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.cloud.XCoreSender;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.DeferredStorageExecutor;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.model.MuteData;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.permission.Actor;
import org.xcore.plugin.permission.RolesWorld;
import org.xcore.plugin.permission.TargetHierarchy;
import org.xcore.plugin.service.FindService;
import org.xcore.plugin.service.moderation.ModerationResult;
import org.xcore.plugin.service.moderation.ModerationService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.ui.menu.AuditHistoryMenu;

import java.time.Duration;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;

import static java.util.concurrent.CompletableFuture.completedFuture;
import static java.util.concurrent.CompletableFuture.failedFuture;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ModerationControllerTest {
    private final RolesWorld world = new RolesWorld();
    private final DeferredStorageExecutor storage = new DeferredStorageExecutor();
    private final ModerationService moderation = mock(ModerationService.class);
    private final Localization locale = mock(Localization.class);
    private final XCoreSender sender = mock(XCoreSender.class);
    private ModerationController controller;
    private Session admin;

    @BeforeEach
    void setUp() {
        world.grants.addRole(RolesWorld.data("admin"), "admin", null, null, "r", Actor.LOCAL_CONSOLE);
        world.grants.addRole(RolesWorld.data("other-admin"), "admin", null, null, "r", Actor.LOCAL_CONSOLE);
        admin = world.join("admin");
        world.staff.logIn(admin);
        when(admin.locale()).thenReturn(locale);
        when(sender.session()).thenReturn(admin);
        when(sender.actor()).thenReturn(new Actor.PlayerActor("admin", admin));
        var async = new Async(storage.executor(), world.main::execute);
        var hierarchy = new TargetHierarchy(world.permissions, world.grants, () -> world.sessionService, async);
        controller = new ModerationController(moderation, mock(FindService.class), world.sessionService,
                mock(AuditHistoryMenu.class), hierarchy, async);
    }

    @Test
    void actionUsesThePlayerWhoseHierarchyWasChecked() {
        var target = RolesWorld.data("player");
        var lookup = new CompletableFuture<PlayerData>();
        when(world.sessionService.resolvePlayerDataAsync("name")).thenReturn(lookup);
        when(moderation.mute(any(), any(), any(), any())).thenAnswer(call -> {
            assertThat(call.<Callable<?>>getArgument(0).call()).isSameAs(target);
            return CompletableFuture.completedFuture(ModerationResult.success(MuteData.builder().uuid("player").name("Player").build()));
        });

        controller.mute(sender, "name", Duration.ofHours(1), "spam");
        verifyNoInteractions(moderation);
        lookup.complete(target);
        // A second lookup would now point at a peer the actor may not moderate.
        when(world.sessionService.resolvePlayerDataAsync("name")).thenReturn(completedFuture(RolesWorld.data("other-admin")));
        settle();

        verify(world.sessionService, times(1)).resolvePlayerDataAsync("name");
        verify(moderation).mute(any(), any(), eq("spam"), eq(Duration.ofHours(1)));
        verify(locale).send(eq("commands-mute-success"), anyMap());
    }

    @Test
    void peerAdminIsDeniedBeforeMutation() {
        when(world.sessionService.resolvePlayerDataAsync("name")).thenReturn(completedFuture(RolesWorld.data("other-admin")));

        controller.mute(sender, "name", Duration.ofHours(1), "spam");
        settle();

        verify(moderation, never()).mute(any(), any(), any(), any());
        verify(locale).send(eq(TargetHierarchy.DENIED_KEY), anyMap());
    }

    @Test
    void leavingDuringLookupPreventsMutation() {
        when(world.sessionService.resolvePlayerDataAsync("name")).thenReturn(completedFuture(RolesWorld.data("player")));

        controller.mute(sender, "name", Duration.ofHours(1), "spam");
        world.leave("admin");
        settle();

        verify(moderation, never()).mute(any(), any(), any(), any());
        verifyNoInteractions(locale);
    }

    @Test
    void losingPermissionDuringLookupPreventsMutation() {
        when(world.sessionService.resolvePlayerDataAsync("name")).thenReturn(completedFuture(RolesWorld.data("player")));

        controller.mute(sender, "name", Duration.ofHours(1), "spam");
        world.staff.logOut(admin);
        settle();

        verify(moderation, never()).mute(any(), any(), any(), any());
        verify(locale).send(eq(TargetHierarchy.DENIED_KEY), anyMap());
    }

    @Test
    void lookupFailureReportsAnErrorWithoutMutation() {
        when(world.sessionService.resolvePlayerDataAsync("name")).thenReturn(failedFuture(new IllegalStateException("mongo down")));

        controller.mute(sender, "name", Duration.ofHours(1), "spam");
        storage.runAll();
        verifyNoInteractions(locale);
        settle();

        verify(moderation, never()).mute(any(), any(), any(), any());
        verify(locale).send(eq("error-processing-request"), anyMap());
    }

    @Test
    void mutationFailureIsReportedOnTheGameThread() {
        when(world.sessionService.resolvePlayerDataAsync("name")).thenReturn(completedFuture(RolesWorld.data("player")));
        var result = new CompletableFuture<ModerationResult<MuteData>>();
        when(moderation.mute(any(), any(), any(), any())).thenReturn(result);
        controller.mute(sender, "name", Duration.ofHours(1), "spam");
        settle();

        result.completeExceptionally(new IllegalStateException("mongo down"));
        verifyNoInteractions(locale);
        world.main.runQueued();

        verify(locale).send(eq("error-processing-request"), anyMap());
    }

    private void settle() {
        while (!storage.isIdle() || world.main.size() > 0) {
            storage.runAll();
            world.main.runQueued();
        }
    }
}
