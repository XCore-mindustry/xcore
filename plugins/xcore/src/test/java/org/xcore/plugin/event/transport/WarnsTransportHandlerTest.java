package org.xcore.plugin.event.transport;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.WarnData;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.service.moderation.ModerationActor;
import org.xcore.plugin.service.moderation.ModerationResult;
import org.xcore.plugin.service.moderation.ModerationService;
import org.xcore.plugin.service.moderation.warn.IssuedWarn;
import org.xcore.plugin.service.moderation.warn.RevokedWarn;
import org.xcore.plugin.service.moderation.warn.WarnNotifier;
import org.xcore.plugin.service.moderation.warn.WarnOrder;
import org.xcore.plugin.service.moderation.warn.WarnService;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages.ModerationWarnCreatedV1;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages.ModerationWarnRequestV1;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages.ModerationWarnResponseV1;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages.ModerationWarnRevokeRequestV1;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages.ModerationWarnRevokeResponseV1;
import org.xcore.protocol.generated.messages.moderation.ModerationWarnResponseV1Status;
import org.xcore.protocol.generated.messages.moderation.ModerationWarnRevokeResponseV1Status;
import org.xcore.protocol.generated.shared.ActorRefV1;
import org.xcore.protocol.generated.shared.ActorRefV1ActorType;
import org.xcore.protocol.generated.shared.ExpirationInfoV1;
import org.xcore.protocol.generated.shared.PlayerRefV1;

import java.time.Instant;
import java.util.concurrent.Callable;

import static java.util.concurrent.CompletableFuture.completedFuture;
import static java.util.concurrent.CompletableFuture.failedFuture;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class WarnsTransportHandlerTest {
    private static final ActorRefV1 ALICE = new ActorRefV1("Alice", "42", ActorRefV1ActorType.DISCORD);

    private final NetworkService network = mock(NetworkService.class);
    private final PlayerDataRepository players = mock(PlayerDataRepository.class);
    private final WarnService warns = mock(WarnService.class);
    private final WarnNotifier notifier = mock(WarnNotifier.class);
    private final WarnData warn = WarnData.builder().uuid("player").pid(7).name("Player").warnId(12)
            .expireDate(Instant.parse("2027-01-01T00:00:00Z")).build();
    private WarnsTransportHandler handler;

    @BeforeEach
    void setUp() {
        var config = new TomlXcoreConfig();
        config.server.name = "mini-pvp";
        handler = new WarnsTransportHandler(network, config, players, warns, notifier);
    }

    @Test
    void aRequestIsCarriedOutForItsDiscordUserAndAnswered() throws Exception {
        var player = PlayerData.builder().uuid("player").build();
        when(players.findByUuid("player")).thenReturn(player);
        when(warns.warn(any(), any())).thenReturn(completedFuture(
                ModerationResult.success(new IssuedWarn(warn, 2, null, "audit-1", false))));
        var request = warnRequest("mini-pvp", ALICE);

        handler.warn(request);

        ArgumentCaptor<Callable<PlayerData>> target = ArgumentCaptor.captor();
        var order = ArgumentCaptor.forClass(WarnOrder.class);
        verify(warns).warn(target.capture(), order.capture());
        assertThat(target.getValue().call()).isSameAs(player);
        assertThat(order.getValue()).isEqualTo(
                new WarnOrder(ModerationActor.onDiscord("Alice", "42"), "spam", "request-1", 2001, "token-1"));
        verify(network).respond(request, new ModerationWarnResponseV1("mini-pvp", "request-1",
                ModerationWarnResponseV1Status.WARNED, 12, 2, "2027-01-01T00:00:00Z", null, "audit-1"));
    }

    @Test
    void anUnknownPlayerIsAnAnswerAndAFailureIsAnError() {
        var request = warnRequest("mini-pvp", ALICE);

        when(warns.warn(any(), any())).thenReturn(completedFuture(ModerationResult.failure(ModerationService.PLAYER_NOT_FOUND_MESSAGE)));
        handler.warn(request);
        verify(network).respond(request, new ModerationWarnResponseV1("mini-pvp", "request-1",
                ModerationWarnResponseV1Status.NOT_FOUND, null, null, null, null, null));

        when(warns.warn(any(), any())).thenReturn(completedFuture(ModerationResult.failure("read-only")));
        handler.warn(request);
        verify(network).respondError(request, WarnsTransportHandler.UNAVAILABLE, "read-only");

        when(warns.warn(any(), any())).thenReturn(failedFuture(new IllegalStateException("mongo down")));
        handler.warn(request);
        verify(network).respondError(eq(request), eq(WarnsTransportHandler.UNAVAILABLE), org.mockito.ArgumentMatchers.contains("server log"));
    }

    @Test
    void aWarnIsTakenBackOrReportedMissing() {
        var request = new ModerationWarnRevokeRequestV1("mini-pvp", "request-1", 12, ALICE);

        when(warns.revoke(anyInt(), any())).thenReturn(completedFuture(ModerationResult.success(new RevokedWarn(warn, 1))));
        handler.revoke(request);
        verify(warns).revoke(12, ModerationActor.onDiscord("Alice", "42"));
        verify(network).respond(request, new ModerationWarnRevokeResponseV1("mini-pvp", "request-1",
                ModerationWarnRevokeResponseV1Status.REVOKED, new PlayerRefV1("player", 7, "Player", null), 1));

        when(warns.revoke(anyInt(), any())).thenReturn(completedFuture(ModerationResult.failure(WarnService.WARN_NOT_FOUND_MESSAGE)));
        handler.revoke(request);
        verify(network).respond(request, new ModerationWarnRevokeResponseV1("mini-pvp", "request-1",
                ModerationWarnRevokeResponseV1Status.NOT_FOUND, null, null));
    }

    @Test
    void aRequestForAnotherServerIsLeftToIt() {
        handler.warn(warnRequest("survival", ALICE));
        handler.revoke(new ModerationWarnRevokeRequestV1("survival", "request-1", 12, ALICE));

        verifyNoInteractions(warns, network);
    }

    @Test
    void anActorWithoutADiscordAccountIsRefused() {
        var anonymous = new ActorRefV1("Alice", null, ActorRefV1ActorType.DISCORD);
        var request = warnRequest("mini-pvp", anonymous);

        handler.warn(request);

        verify(network).respondError(eq(request), eq(WarnsTransportHandler.INVALID_REQUEST), any());
        verifyNoInteractions(warns);
    }

    @Test
    void aWarnFromAnotherServerIsShownHere() {
        handler.created(created("mini-pvp"));
        verifyNoInteractions(notifier);

        handler.created(created("survival"));
        verify(notifier).show("player");
    }

    private static ModerationWarnRequestV1 warnRequest(String server, ActorRefV1 actor) {
        return new ModerationWarnRequestV1(server, "request-1", "player", actor, "spam", 2001, "token-1");
    }

    private static ModerationWarnCreatedV1 created(String server) {
        return new ModerationWarnCreatedV1(12, new PlayerRefV1("player", 7, "Player", null), ALICE, "spam",
                new ExpirationInfoV1("2027-01-01T00:00:00Z", false), 1, null, null, server, "2026-12-01T00:00:00Z");
    }
}
