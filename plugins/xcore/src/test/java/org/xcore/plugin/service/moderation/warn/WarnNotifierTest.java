package org.xcore.plugin.service.moderation.warn;

import mindustry.gen.Player;
import mindustry.net.NetConnection;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.DeferredStorageExecutor;
import org.xcore.plugin.database.repository.WarnDataRepository;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.WarnData;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class WarnNotifierTest {
    private final WarnDataRepository warns = mock(WarnDataRepository.class);
    private final SessionService sessions = mock(SessionService.class);
    private final DeferredStorageExecutor storage = new DeferredStorageExecutor();
    private final WarnNotifier notifier = new WarnNotifier(warns, sessions, new Async(storage.executor(), Runnable::run));
    private final Localization locale = mock(Localization.class);
    private final Session session = mock(Session.class);
    private final WarnData warn = WarnData.builder().uuid("player").warnId(12).adminName("Mod").reason("spam")
            .expireDate(Instant.now().plus(Duration.ofHours(1))).build();

    @BeforeEach
    void setUp() {
        session.data = PlayerData.builder().uuid("player").build();
        session.player = mock(Player.class);
        session.player.con = mock(NetConnection.class);
        when(session.player.isAdded()).thenReturn(true);
        when(session.player.con.isConnected()).thenReturn(true);
        when(session.locale()).thenReturn(locale);
        when(locale.t(any(), anyMap())).thenReturn("notice");
        when(sessions.getActive("player")).thenReturn(session);
        when(warns.claimUnseen("player")).thenReturn(List.of(warn));
    }

    @Test
    void aPlayerHereIsShownTheWarnsTheyHaveNotSeen() {
        notifier.show("player");
        verifyNoInteractions(locale);
        storage.runAll();

        verify(locale).send(eq("warn-notice"), anyMap());
        verify(warns, never()).markUnseen(any());
    }

    @Test
    void aPlayerElsewhereKeepsTheirWarnsUnseen() {
        when(sessions.getActive("player")).thenReturn(null);

        notifier.show("player");

        assertThat(storage.isIdle()).isTrue();
        verifyNoInteractions(warns);
    }

    @Test
    void aPlayerWhoLeftMeanwhileSeesTheWarnNextTime() {
        notifier.show(session);
        when(sessions.getActive("player")).thenReturn(null);
        doAnswer(call -> {
            call.<Runnable>getArgument(0).run();
            return null;
        }).when(storage.executor()).execute(any());
        storage.runAll();

        verifyNoInteractions(locale);
        verify(warns).markUnseen(List.of(warn));
    }

    @Test
    void theNoticeNamesTheWarnAndHowLongItCounts() {
        var args = WarnNotifier.noticeArgs(warn);

        assertThat(args).containsEntry("warn", "W-12").containsEntry("adminName", "Mod").containsEntry("reason", "spam");
        assertThat((long) args.get("duration")).isBetween(3500L, 3600L);
    }
}
