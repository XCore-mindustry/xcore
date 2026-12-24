package org.xcore.plugin.service.moderation.warn;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.InlineStorageExecutor;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.WarnDataRepository;
import org.xcore.plugin.model.AuditAction;
import org.xcore.plugin.model.AuditDetails;
import org.xcore.plugin.model.AuditRecord;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.WarnData;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.service.moderation.ModerationActor;
import org.xcore.plugin.service.moderation.ModerationAudit;
import org.xcore.plugin.service.moderation.warn.WarnEscalation.Outcome;
import org.xcore.plugin.service.moderation.warn.WarnLadder.Punishment;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages.ModerationWarnCreatedV1;
import org.xcore.protocol.generated.shared.WarnEscalationV1Outcome;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static java.util.concurrent.CompletableFuture.completedFuture;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class WarnServiceTest {
    private static final ModerationActor BOT_USER = ModerationActor.onDiscord("Alice", "42");

    private final WarnDataRepository warns = mock(WarnDataRepository.class);
    private final WarnEscalator escalator = mock(WarnEscalator.class);
    private final WarnNotifier notifier = mock(WarnNotifier.class);
    private final ModerationAudit audit = mock(ModerationAudit.class);
    private final NetworkService network = mock(NetworkService.class);
    private final PlayerData player = PlayerData.builder().uuid("player").pid(7).nickname("Player").build();
    private WarnService service;

    @BeforeEach
    void setUp() {
        var config = new TomlXcoreConfig();
        config.server.name = "mini-pvp";
        service = new WarnService(warns, WarnLadderTest.ladder(), escalator, notifier, audit, network, config,
                new Async(InlineStorageExecutor.create(), Runnable::run));
        when(escalator.escalate(any(), any(), any())).thenReturn(completedFuture(null));
        when(warns.insertOnce(any())).thenAnswer(call -> {
            WarnData warn = call.getArgument(0);
            warn.warnId = 12;
            return warn;
        });
        when(warns.activeOf("player")).thenReturn(List.of(new WarnData(), new WarnData()));
        when(audit.append(any(), any(), any(), any(), any())).thenReturn(AuditRecord.builder().auditId("audit-1").build());
    }

    @Test
    void aWarnIsStoredAuditedAnnouncedAndShown() {
        var order = new WarnOrder(BOT_USER, "spam", "request-1", 2001, "token-1");

        var issued = service.warn(() -> player, order).join().getData().orElseThrow();

        assertThat(issued.activeWarns()).isEqualTo(2);
        assertThat(issued.auditId()).isEqualTo("audit-1");
        assertThat(issued.warn().adminDiscordId).isEqualTo("42");
        assertThat(issued.warn().requestId).isEqualTo("request-1");
        assertThat(issued.warn().expireDate).isCloseTo(Instant.now().plus(Duration.ofDays(30)), within(Duration.ofMinutes(1)));

        var details = ArgumentCaptor.forClass(AuditDetails.class);
        verify(audit).append(eq(AuditAction.WARN), any(), eq(BOT_USER), eq("spam"), details.capture());
        assertThat(details.getValue().extra).isEqualTo(
                Map.of("warn_id", "12", "active_warns", "2", "case", "2001", "case_action_token", "token-1"));

        var event = ArgumentCaptor.forClass(ModerationWarnCreatedV1.class);
        verify(network).post(event.capture());
        assertThat(event.getValue().warnId()).isEqualTo(12);
        assertThat(event.getValue().target().playerPid()).isEqualTo(7);
        assertThat(event.getValue().escalation()).isNull();
        assertThat(event.getValue().server()).isEqualTo("mini-pvp");
        verify(notifier).show("player");
    }

    @Test
    void theEventTellsWhatTheLadderDidEvenWhenItFailed() {
        when(escalator.escalate(any(), any(), any()))
                .thenReturn(completedFuture(new WarnEscalation(Punishment.MUTE, Outcome.FAILED, null)));

        var result = service.warn(() -> player, WarnOrder.command(ModerationActor.CONSOLE, "spam")).join();

        assertThat(result.isSuccess()).isTrue();
        var event = ArgumentCaptor.forClass(ModerationWarnCreatedV1.class);
        verify(network).post(event.capture());
        assertThat(event.getValue().escalation().outcome()).isEqualTo(WarnEscalationV1Outcome.FAILED);
    }

    @Test
    void aWarnThatWasStoredIsNotReportedAsFailed() {
        when(warns.activeOf("player")).thenReturn(List.of(new WarnData(), new WarnData()))
                .thenThrow(new IllegalStateException("mongo down"));

        var issued = service.warn(() -> player, WarnOrder.command(ModerationActor.CONSOLE, "spam")).join().getData().orElseThrow();

        assertThat(issued.activeWarns()).isEqualTo(3);
        verify(audit).append(eq(AuditAction.WARN), any(), any(), any(), any());
        verify(network).post(any());
    }

    @Test
    void aRepeatedRequestReportsItsWarnAndDoesNothingAgain() {
        var stored = WarnData.builder().uuid("player").warnId(5).build();
        doReturn(stored).when(warns).insertOnce(any());

        var issued = service.warn(() -> player, new WarnOrder(BOT_USER, "spam", "request-1", null, null)).join()
                .getData().orElseThrow();

        assertThat(issued.repeated()).isTrue();
        assertThat(issued.warn()).isSameAs(stored);
        verifyNoInteractions(audit, escalator, network, notifier);
    }

    @Test
    void anUnknownPlayerOrAReadOnlyDatabaseStoresNothing() {
        var order = WarnOrder.command(ModerationActor.CONSOLE, "spam");
        assertThat(service.warn(() -> null, order).join().isPlayerNotFound()).isTrue();

        when(warns.isReadOnly()).thenReturn(true);
        var refused = service.warn(() -> player, order).join();
        assertThat(refused.isSuccess()).isFalse();
        assertThat(refused.isPlayerNotFound()).isFalse();
        verify(warns, never()).insertOnce(any());
        verifyNoInteractions(audit, escalator, network, notifier);
    }

    @Test
    void takingBackAWarnLeavesANoteThatNamesIt() {
        when(warns.deleteActive(12)).thenReturn(WarnData.builder().uuid("player").pid(7).name("Player").warnId(12).reason("spam").build());
        when(warns.activeOf("player")).thenReturn(List.of(new WarnData()));

        var revoked = service.revoke(12, ModerationActor.CONSOLE).join().getData().orElseThrow();

        assertThat(revoked.activeWarns()).isEqualTo(1);
        var details = ArgumentCaptor.forClass(AuditDetails.class);
        verify(audit).append(eq(AuditAction.NOTE), any(), eq(ModerationActor.CONSOLE), eq("spam"), details.capture());
        assertThat(details.getValue().extra).isEqualTo(Map.of("kind", "warn_revoked", "warn_id", "12"));
    }

    @Test
    void aWarnThatIsNotActiveCannotBeTakenBack() {
        assertThat(service.revoke(12, ModerationActor.CONSOLE).join().getMessage()).contains(WarnService.WARN_NOT_FOUND_MESSAGE);
        verifyNoInteractions(audit);
    }
}
