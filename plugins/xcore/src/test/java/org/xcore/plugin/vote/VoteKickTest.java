package org.xcore.plugin.vote;

import arc.Application;
import arc.Core;
import arc.files.Fi;
import com.ospx.flubundle.Bundle;
import mindustry.gen.Player;
import mindustry.net.Packets;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.session.Session;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages.ModerationVoteKickCreatedV1;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.session.SessionService;
import org.xcore.protocol.generated.messages.server.ServerMessages.ServerActionV1;

import java.util.Locale;

import static arc.util.Strings.stripColors;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class VoteKickTest {
    private Application originalApp;
    private arc.func.Intf<Player> originalHook;
    private VoteService service;

    @BeforeEach
    void setUp() {
        originalApp = Core.app;
        originalHook = VoteKick.onKick;
        Core.app = mock(Application.class);
        service = new VoteService(new org.xcore.plugin.event.RoundScope());
    }

    @AfterEach
    void tearDown() {
        service.stop();
        VoteKick.setOnKick(originalHook);
        Core.app = originalApp;
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void successExplainsDisconnectionOnlyWhenTargetDisconnects(boolean disconnected) {
        var bundle = new Bundle(Locale.ENGLISH);
        bundle.addSource(new Fi("src/main/resources/bundles"));
        var sessions = mock(SessionService.class);
        var network = mock(NetworkService.class);
        var starter = mock(Player.class);
        starter.id = 1;
        when(starter.uuid()).thenReturn("starter-uuid");
        when(starter.plainName()).thenReturn("Starter");
        var target = mock(Player.class);
        target.id = 2;
        when(target.uuid()).thenReturn("target-uuid");
        when(target.coloredName()).thenReturn("Target");
        when(target.plainName()).thenReturn("Target");
        var config = new TomlSecretsConfig();
        config.moderation.votekick.voteDurationSeconds = 10_000f;
        var vote = new VoteKick(starter, target, "test", bundle, sessions, network,
                service, new TomlXcoreConfig(), config, mock(LinkedVoters.class));
        var rolledBack = new java.util.ArrayList<Player>();
        VoteKick.setOnKick(player -> {
            rolledBack.add(player);
            return 12;
        });
        service.startVote(vote);
        vote.voted.put(starter.id, 1);

        if (disconnected) {
            service.handleLeave(target);
        } else {
            vote.success();
        }

        String key = disconnected ? "votekick-success-disconnected" : "votekick-success";
        var args = Bundle.args("target", "Target", "minutes", config.moderation.votekick.banDurationMinutes);
        verify(sessions).broadcast(eq(key), eq(args));
        verify(sessions, never()).broadcast(eq(disconnected ? "votekick-success" : "votekick-success-disconnected"), anyMap());
        // Discord shows the message as text, so it goes out without the bundle's colour tags.
        verify(network).post(new ServerActionV1(stripColors(bundle.format(Locale.ENGLISH, key, args)), new TomlXcoreConfig().server.name));
        verify(target).kick(Packets.KickReason.vote, (long) config.moderation.votekick.banDurationMinutes * 60_000);
        assertThat(rolledBack).containsExactly(target);
        verify(network).post(argThat(event -> event instanceof ModerationVoteKickCreatedV1 kick
                && Integer.valueOf(12).equals(kick.rolledBack())));
        assertThat(service.isVoting()).isFalse();
        assertThat(vote.end.isActive()).isFalse();

        for (Locale locale : bundle.getAvailableLocales()) {
            assertThat(bundle.keys(locale)).contains(key);
            assertThat(bundle.format(locale, key, args)).contains("Target", "30");
        }
        assertThat(bundle.format(Locale.of("ru"), key, args).contains("игрок отключился во время голосования"))
                .isEqualTo(disconnected);
    }

    @Test
    void targetWhoLeavesKeepsTheirPidInTheVoteKickEvent() {
        var sessions = mock(SessionService.class);
        var network = mock(NetworkService.class);
        var starter = mock(Player.class);
        starter.id = 1;
        var target = mock(Player.class);
        target.id = 2;
        when(target.uuid()).thenReturn("target-uuid");
        when(target.coloredName()).thenReturn("Target");
        var targetSession = mock(Session.class);
        targetSession.data = new PlayerData("target-uuid", true);
        targetSession.data.pid = 42;
        targetSession.data.nickname = "Target";
        when(sessions.get(target)).thenReturn(targetSession);
        var config = new TomlSecretsConfig();
        config.moderation.votekick.voteDurationSeconds = 10_000f;
        var vote = new VoteKick(starter, target, "test", new Bundle(Locale.ENGLISH), sessions, network,
                service, new TomlXcoreConfig(), config, mock(LinkedVoters.class));
        service.startVote(vote);
        vote.voted.put(starter.id, 1);

        // Logout removes the session before the vote hears that the target left.
        when(sessions.get(target)).thenReturn(null);
        service.handleLeave(target);

        verify(network).post(argThat((Object event) -> event instanceof ModerationVoteKickCreatedV1 created
                && Integer.valueOf(42).equals(created.target().playerPid())
                && "Target".equals(created.target().playerName())));
    }
}
