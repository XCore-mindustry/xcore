package org.xcore.plugin.service.moderation.warn;

import org.junit.jupiter.api.Test;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.DeferredStorageExecutor;
import org.xcore.plugin.database.repository.BanDataRepository;
import org.xcore.plugin.database.repository.MuteDataRepository;
import org.xcore.plugin.model.BanData;
import org.xcore.plugin.model.MuteData;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.WarnData;
import org.xcore.plugin.service.moderation.ModerationActor;
import org.xcore.plugin.service.moderation.ModerationResult;
import org.xcore.plugin.service.moderation.ModerationService;
import org.xcore.plugin.service.moderation.warn.WarnEscalation.Outcome;
import org.xcore.plugin.service.moderation.warn.WarnLadder.Punishment;

import java.time.Duration;
import java.time.Instant;

import static java.util.concurrent.CompletableFuture.completedFuture;
import static java.util.concurrent.CompletableFuture.failedFuture;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class WarnEscalatorTest {
    private static final Instant TOMORROW = Instant.now().plus(Duration.ofDays(1));

    private final ModerationService moderation = mock(ModerationService.class);
    private final MuteDataRepository mutes = mock(MuteDataRepository.class);
    private final BanDataRepository bans = mock(BanDataRepository.class);
    private final PlayerData player = PlayerData.builder().uuid("player").pid(7).nickname("Player").ip("192.0.2.1").build();

    @Test
    void belowTheFirstStepNothingHappens() {
        assertThat(escalate(2, "3", "mute", "1d")).isNull();
        verifyNoInteractions(moderation, mutes, bans);
    }

    @Test
    void theStepIsGivenAsAnOrdinaryMuteThatNamesTheWarn() {
        when(moderation.mute(any(), any(), any(), any()))
                .thenReturn(completedFuture(ModerationResult.success(MuteData.builder().expireDate(TOMORROW).build())));

        assertThat(escalate(3, "3", "mute", "1d")).isEqualTo(new WarnEscalation(Punishment.MUTE, Outcome.APPLIED, TOMORROW));
        verify(moderation).mute(any(), eq(ModerationActor.CONSOLE), eq("Warn W-12, 3 active: spam"), eq(Duration.ofDays(1)));
    }

    @Test
    void aBanStepKicksAndCanBePermanent() {
        banSucceeds();

        assertThat(escalate(5, "5", "ban", "permanent")).isEqualTo(new WarnEscalation(Punishment.BAN, Outcome.APPLIED, null));
        verify(moderation).banUuidOrIp(eq("player"), eq("192.0.2.1"), eq("Player"), eq(ModerationActor.CONSOLE), any(), isNull());
    }

    @Test
    void anAddressSomebodyElseIsBannedOnIsLeftToTheirBan() {
        banSucceeds();
        when(bans.isIpBannedForAnother("192.0.2.1", "player")).thenReturn(true);

        assertThat(escalate(5, "5", "ban", "7d").outcome()).isEqualTo(Outcome.APPLIED);
        verify(moderation).banUuidOrIp(eq("player"), isNull(), any(), any(), any(), eq(Duration.ofDays(7)));
    }

    private void banSucceeds() {
        when(moderation.banUuidOrIp(any(), any(), any(), any(), any(), any()))
                .thenReturn(completedFuture(ModerationResult.success(BanData.builder().build())));
    }

    @Test
    void aLongerPunishmentIsNotShortened() {
        var month = Instant.now().plus(Duration.ofDays(30));
        when(mutes.findByUuid("player")).thenReturn(MuteData.builder().expireDate(month).build());

        assertThat(escalate(3, "3", "mute", "1d")).isEqualTo(new WarnEscalation(Punishment.MUTE, Outcome.KEPT, month));
        verifyNoInteractions(moderation);
    }

    @Test
    void aShorterOrEndedPunishmentIsReplaced() {
        when(moderation.mute(any(), any(), any(), any()))
                .thenReturn(completedFuture(ModerationResult.success(MuteData.builder().expireDate(TOMORROW).build())));

        for (var end : new Instant[]{Instant.now().plusSeconds(60), Instant.now().minusSeconds(60)}) {
            when(mutes.findByUuid("player")).thenReturn(MuteData.builder().expireDate(end).build());
            assertThat(escalate(3, "3", "mute", "1d").outcome()).isEqualTo(Outcome.APPLIED);
        }
    }

    @Test
    void aPunishmentThatCouldNotBeGivenIsReportedNotThrown() {
        var failed = new WarnEscalation(Punishment.MUTE, Outcome.FAILED, null);

        when(moderation.mute(any(), any(), any(), any())).thenReturn(failedFuture(new IllegalStateException("mongo down")));
        assertThat(escalate(3, "3", "mute", "1d")).isEqualTo(failed);
        when(moderation.mute(any(), any(), any(), any())).thenReturn(completedFuture(ModerationResult.failure("refused")));
        assertThat(escalate(3, "3", "mute", "1d")).isEqualTo(failed);
        when(mutes.findByUuid("player")).thenThrow(new IllegalStateException("mongo down"));
        assertThat(escalate(3, "3", "mute", "1d")).isEqualTo(failed);
    }

    private WarnEscalation escalate(int active, String... steps) {
        var storage = new DeferredStorageExecutor();
        var escalator = new WarnEscalator(WarnLadderTest.ladder(steps), moderation, mutes, bans,
                new Async(storage.executor(), Runnable::run));
        var warn = WarnData.builder().uuid("player").warnId(12).reason("spam").build();
        var escalation = escalator.escalate(player, new IssuedWarn(warn, active, null, null, false), ModerationActor.CONSOLE);
        storage.runAll();
        return escalation.join();
    }
}
