package org.xcore.plugin.service;

import mindustry.game.Team;
import mindustry.gen.PingLocationCallPacket;
import mindustry.input.InputHandler;
import mindustry.net.ValidateException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.testkit.fixtures.HeadlessWorld;
import org.xcore.testkit.fixtures.MockPlayer;
import org.xcore.testkit.fixtures.junit.WithHeadlessWorld;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@WithHeadlessWorld
class MutedPingFilterTest {

    private SecurityService security;
    private MockPlayer sender;
    private MockPlayer teammate;

    @BeforeEach
    void setUp(HeadlessWorld world) {
        security = mock(SecurityService.class);
        sender = world.addPlayer("Sender", Team.sharded);
        teammate = world.addPlayer("Teammate", Team.sharded);
        new MutedPingFilter(security).init();
    }

    @Test
    @DisplayName("a muted player's ping reaches others without its text")
    void mutedPing_losesText() {
        when(security.checkAndNotifyMuted(sender.player())).thenReturn(true);

        assertThatThrownBy(() -> InputHandler.pingLocation(sender.player(), 80f, 160f, "hello"))
                .isInstanceOf(ValidateException.class);

        assertThat(teammate.sentPackets(PingLocationCallPacket.class)).singleElement().satisfies(ping -> {
            assertThat(ping.player).isSameAs(sender.player());
            assertThat(ping.x).isEqualTo(80f);
            assertThat(ping.y).isEqualTo(160f);
            assertThat(ping.text).isNull();
        });
    }

    @Test
    @DisplayName("a ping without text is not checked for a mute")
    void pingWithoutText_isAllowed() {
        assertThatCode(() -> InputHandler.pingLocation(sender.player(), 80f, 160f, null)).doesNotThrowAnyException();
        verify(security, never()).checkAndNotifyMuted(any());
    }

    @Test
    @DisplayName("a player who is not muted keeps the text")
    void unmutedPing_keepsText() {
        assertThatCode(() -> InputHandler.pingLocation(sender.player(), 80f, 160f, "hello")).doesNotThrowAnyException();
    }
}
