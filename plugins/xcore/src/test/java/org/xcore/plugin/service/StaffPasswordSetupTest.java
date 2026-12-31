package org.xcore.plugin.service;

import mindustry.gen.Player;
import mindustry.net.NetConnection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.xcore.plugin.concurrent.RealStorageExecutor;
import org.xcore.plugin.concurrent.StorageExecutor;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.permission.StaffEnrollments;
import org.xcore.plugin.service.AdminAuthService.PasswordVerificationResult;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.ui.MenuService;

import java.time.Clock;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class StaffPasswordSetupTest {
    private static final long WAIT_MS = 2_000;

    private final StaffEnrollments enrollments = new StaffEnrollments(Clock.systemUTC());
    private final AdminAuthService adminAuthService = mock(AdminAuthService.class);
    private final SessionService sessionService = mock(SessionService.class);
    private final MenuService menuService = mock(MenuService.class);
    private final Localization local = mock(Localization.class);
    private final Session session = mock(Session.class);
    private StorageExecutor storageExecutor;
    private StaffPasswordSetup setup;

    @BeforeEach
    void setUp() {
        storageExecutor = RealStorageExecutor.create();
        setup = new StaffPasswordSetup(enrollments, adminAuthService, sessionService, storageExecutor,
                Runnable::run, menuService);

        Player player = mock(Player.class);
        when(player.uuid()).thenReturn("uuid-1");
        when(player.plainName()).thenReturn("Tester");
        when(player.isAdded()).thenReturn(true);
        player.con = connection();
        session.player = player;
        session.data = new PlayerData();
        session.data.uuid = "uuid-1";
        when(session.locale()).thenReturn(local);

        when(adminAuthService.mayLogInAsStaff(any())).thenReturn(true);
        when(adminAuthService.createPassword(any(), anyString())).thenAnswer(call -> {
            // The storage stage writes only the copy it was handed.
            call.<PlayerData>getArgument(0).password = "hash of " + call.getArgument(1);
            return new PasswordVerificationResult(true, true, "commands-login-admin-password-created");
        });
    }

    @AfterEach
    void tearDown() {
        storageExecutor.shutdown();
    }

    @Test
    @DisplayName("an invited player types a password into the window, is logged in, and cannot do it twice")
    void setsThePasswordOnce() {
        setup.invite(session);
        verify(local).send(eq("commands-staff-setup-invite"), any());

        // Phone keyboards add a space after a word.
        window(1).accept("newPassword123 ");

        verify(local, timeout(WAIT_MS)).send(eq("commands-login-admin-password-created"), any());
        verify(adminAuthService).grantAdmin(session.player, session);
        verify(sessionService, timeout(WAIT_MS)).persistData(session.data);
        assertThat(session.data.password).isEqualTo("hash of newPassword123");
        assertThat(enrollments.pending(session.player)).as("the invitation is spent").isFalse();

        setup.open(session);
        verify(local).send(eq("commands-staff-setup-has-password"), any());
        window(1);
    }

    @Test
    @DisplayName("a password that is too short or has a space in it opens the window again")
    void unusablePasswordAsksAgain() {
        setup.invite(session);

        window(1).accept("short");
        verify(local).send(eq("error-admin-password-too-short"), any());

        window(2).accept("two words");
        verify(local).send(eq("commands-staff-setup-password-spaces"), any());

        window(3);
        verify(adminAuthService, never()).createPassword(any(), anyString());
        assertThat(enrollments.pending(session.player)).isTrue();
    }

    @Test
    @DisplayName("without an invitation on this very connection there is no window, and an open one sets nothing")
    void otherConnection() {
        setup.open(session);
        verify(local).send(eq("commands-staff-setup-no-invite"), any());
        window(0);

        setup.invite(session);
        Consumer<String> window = window(1);
        // A forged client with the same uuid is another connection.
        session.player.con = connection();
        window.accept("newPassword123");

        verify(local, times(2)).send(eq("commands-staff-setup-no-invite"), any());
        verify(adminAuthService, never()).createPassword(any(), anyString());
        assertThat(session.data.password).isNullOrEmpty();
    }

    @Test
    @DisplayName("losing the last staff role while the password is hashed refuses the setup and keeps no password")
    void staffRoleRemovedMeanwhile() {
        // Opening the window, answering it, and after the hashing.
        when(adminAuthService.mayLogInAsStaff(any())).thenReturn(true, true, false);
        setup.invite(session);

        window(1).accept("newPassword123");

        verify(local, timeout(WAIT_MS)).send(eq("commands-login-request-approval-discord"), any());
        verify(adminAuthService, never()).grantAdmin(any(), any());
        verify(sessionService, never()).persistData(any());
        assertThat(session.data.password).isNullOrEmpty();
        assertThat(enrollments.pending(session.player)).as("the invitation is not spent").isTrue();
    }

    /** Checks that the window was opened {@code times} times in all, and returns its last answer handler. */
    @SuppressWarnings("unchecked")
    private Consumer<String> window(int times) {
        ArgumentCaptor<Consumer<String>> submit = ArgumentCaptor.forClass(Consumer.class);
        verify(menuService, times(times)).openTextPrompt(eq(session), any(), any(), anyInt(), any(), anyBoolean(),
                submit.capture(), any());
        return times == 0 ? null : submit.getValue();
    }

    private static NetConnection connection() {
        NetConnection con = mock(NetConnection.class);
        when(con.isConnected()).thenReturn(true);
        con.usid = "usid-1";
        return con;
    }
}
