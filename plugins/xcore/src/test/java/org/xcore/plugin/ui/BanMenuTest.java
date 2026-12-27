package org.xcore.plugin.ui;

import jakarta.inject.Provider;
import mindustry.gen.Player;
import mindustry.net.NetConnection;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.InlineStorageExecutor;
import org.xcore.plugin.service.moderation.ModerationActor;
import org.xcore.plugin.permission.TargetHierarchyFixture;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.model.BanData;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.service.TimeService;
import org.xcore.plugin.service.moderation.ModerationResult;
import org.xcore.plugin.service.moderation.ModerationService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionFixture;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.ui.flow.MenuMode;
import org.xcore.plugin.ui.menu.BanMenu;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BanMenuTest {

    private SessionService sessionService;
    private ModerationService moderationService;
    private TimeService timeService;
    private MindustryMenuGateway gateway;
    private MenuService menuService;
    private BanMenu banMenu;
    private Session session;
    private Player target;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        sessionService = mock(SessionService.class);
        moderationService = mock(ModerationService.class);
        timeService = mock(TimeService.class);
        gateway = mock(MindustryMenuGateway.class);

        Provider<SessionService> sessionProvider = mock(Provider.class);
        when(sessionProvider.get()).thenReturn(sessionService);
        menuService = new MenuService(sessionProvider, gateway);
        banMenu = new BanMenu(new TomlSecretsConfig(), sessionService, moderationService, timeService, menuService,
                TargetHierarchyFixture.none(), new Async(InlineStorageExecutor.create(), Runnable::run));
        banMenu.init();

        session = session("admin-uuid", 1);
        target = target("target-uuid");

        PlayerData targetData = new PlayerData("target-uuid", false);
        targetData.uuid = "target-uuid";
        targetData.pid = 42;

        when(sessionService.get(session.player)).thenReturn(session);
        when(sessionService.get(session.data.uuid)).thenReturn(session);
        when(sessionService.getOrLoadFromDbAsync("target-uuid")).thenReturn(CompletableFuture.completedFuture(targetData));
        when(timeService.parsePeriod("2d", java.util.concurrent.TimeUnit.DAYS)).thenReturn(Instant.ofEpochMilli(Duration.ofDays(2).toMillis()));
    }

    @Test
    @DisplayName("open starts duration prompt through MenuService and does not set textHandler")
    void open_startsDurationPromptThroughMenuService() {
        banMenu.open(session.player, target);

        assertThat(session.activePrompt()).isNotNull();
        assertThat(session.textHandler).isNull();
        verify(gateway).textInput(eq(session.player), eq(0), eq("ban-menu-duration-title"), eq("ban-menu-duration-message"), eq(64), eq("1d"), eq(false));
    }

    @Test
    @DisplayName("duration submit opens reason prompt and clears stale handler")
    void durationSubmit_opensReasonPrompt() {
        banMenu.open(session.player, target);

        menuService.onTextInput(session, "2d");

        assertThat(session.activePrompt()).isNotNull();
        assertThat(session.textHandler).isNull();
        verify(gateway).textInput(eq(session.player), eq(0), eq("ban-menu-reason-title"), eq("ban-menu-reason-message"), eq(256), eq(""), eq(false));
    }

    @Test
    @DisplayName("invalid duration reopens duration prompt without stale textHandler")
    void durationSubmit_invalidDurationReopensDurationPrompt() {
        banMenu.open(session.player, target);

        menuService.onTextInput(session, "bad");

        verify(session.localization).send(eq("error-wrong-ban-period"), anyMap());
        assertThat(session.activePrompt()).isNotNull();
        assertThat(session.textHandler).isNull();
        verify(gateway, times(2)).textInput(eq(session.player), eq(0), eq("ban-menu-duration-title"), eq("ban-menu-duration-message"), eq(64), eq("1d"), eq(false));
    }

    @Test
    @DisplayName("duration cancel clears draft and does not call moderation service")
    void durationCancel_clearsDraft() {
        banMenu.open(session.player, target);

        menuService.onTextInput(session, null);

        assertThat(session.activePrompt()).isNull();
        assertThat(session.textHandler).isNull();
        assertThat(session.hasDraft(draftClass())).isFalse();
        verify(moderationService, never()).ban(any(), any(), any(), any(), eq(true));
        verify(session.localization).send(eq("ban-cancelled"), anyMap());
    }

    @Test
    @DisplayName("reason submit opens confirmation follow-up screen with no active prompt")
    void reasonSubmit_opensConfirmationScreen() {
        banMenu.open(session.player, target);
        menuService.onTextInput(session, "2d");

        menuService.onTextInput(session, "griefing");

        assertThat(session.activePrompt()).isNull();
        assertThat(session.textHandler).isNull();
        assertThat(session.activeScreen()).isNotNull();
        assertThat(session.activeScreen().mode()).isEqualTo(MenuMode.FOLLOW_UP);
        verify(gateway).followUpMenu(eq(session.player), eq(0), eq("ban-menu-confirm-title"), anyString(), any());
    }

    @Test
    @DisplayName("reason cancel returns to duration prompt without stale textHandler")
    void reasonCancel_returnsToDurationPrompt() {
        banMenu.open(session.player, target);
        menuService.onTextInput(session, "2d");

        menuService.onTextInput(session, null);

        assertThat(session.activePrompt()).isNotNull();
        assertThat(session.textHandler).isNull();
        verify(gateway).textInput(eq(session.player), eq(0), eq("ban-menu-duration-title"), eq("ban-menu-duration-message"), eq(64), eq("2d"), eq(false));
    }

    @Test
    @DisplayName("perm is confirmed as a permanent ban and applied without a duration")
    void permanentBan() {
        BanData ban = new BanData();
        ban.name = "Target";
        when(moderationService.ban(any(), any(), eq("griefing"), isNull(), eq(true)))
                .thenReturn(CompletableFuture.completedFuture(ModerationResult.success(ban)));

        banMenu.open(session.player, target);
        menuService.onTextInput(session, "perm");
        menuService.onTextInput(session, "griefing");
        verify(session.localization).t("audit-menu-duration-permanent");

        menuService.onMenuOption(session, 0);

        verify(moderationService).ban(any(), any(), eq("griefing"), isNull(), eq(true));
        verify(session.localization).send(eq("commands-ban-success"), anyMap());
    }

    @Test
    @DisplayName("confirm action applies ban through moderation service and clears draft")
    void confirmAction_appliesBan() {
        BanData ban = new BanData();
        ban.name = "Target";
        when(moderationService.ban(any(), eq(ModerationActor.of(session.player.name, session.data.discordId)), eq("griefing"), eq(Duration.ofDays(2)), eq(true)))
                .thenReturn(CompletableFuture.completedFuture(ModerationResult.success(ban)));

        banMenu.open(session.player, target);
        menuService.onTextInput(session, "2d");
        menuService.onTextInput(session, "griefing");

        menuService.onMenuOption(session, 0);

        verify(moderationService).ban(any(), eq(ModerationActor.of(session.player.name, session.data.discordId)), eq("griefing"), eq(Duration.ofDays(2)), eq(true));
        assertThat(session.hasDraft(draftClass())).isFalse();
        verify(sessionService).broadcast(eq("tempban-player-banned"), anyMap());
        verify(session.localization).send(eq("commands-ban-success"), anyMap());
        assertThat(session.activeScreen()).isNull();
        verify(gateway).hideFollowUpMenu(eq(session.player), eq(0));
    }

    @Test
    @DisplayName("a ban that throws ends the flow with an internal error")
    void confirmAction_banFailureEndsTheFlow() {
        when(moderationService.ban(any(), any(), anyString(), any(), eq(true)))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("database down")));

        banMenu.open(session.player, target);
        menuService.onTextInput(session, "2d");
        menuService.onTextInput(session, "griefing");

        menuService.onMenuOption(session, 0);

        assertThat(session.hasDraft(draftClass())).isFalse();
        assertThat(session.activeScreen()).isNull();
        verify(session.localization).send(eq("error-internal"), anyMap());
        verify(gateway).hideFollowUpMenu(eq(session.player), eq(0));
    }

    @Test
    void pendingBanCannotBeSubmittedTwiceOrCloseANewerMenu() {
        var pending = new CompletableFuture<ModerationResult<BanData>>();
        when(moderationService.ban(any(), any(), any(), any(), eq(true))).thenReturn(pending);
        banMenu.open(session.player, target);
        menuService.onTextInput(session, "2d");
        menuService.onTextInput(session, "griefing");
        menuService.onMenuOption(session, 0);
        menuService.onMenuOption(session, 0);
        verify(moderationService, times(1)).ban(any(), any(), any(), any(), eq(true));

        banMenu.open(session.player, target);
        var newerPrompt = session.activePrompt();
        var newerDraft = session.getDraft(draftClass());
        pending.complete(ModerationResult.success(BanData.builder().name("Target").build()));

        assertThat(session.activePrompt()).isSameAs(newerPrompt);
        assertThat(session.getDraft(draftClass())).isSameAs(newerDraft);
        verify(sessionService).broadcast(eq("tempban-player-banned"), anyMap());
        verify(session.localization, never()).send(eq("commands-ban-success"), anyMap());
    }

    @Test
    @DisplayName("confirm cancel clears draft, hides follow-up, and clears UI state")
    void confirmCancel_clearsDraftAndHidesFollowUp() {
        banMenu.open(session.player, target);
        menuService.onTextInput(session, "2d");
        menuService.onTextInput(session, "griefing");

        menuService.onMenuOption(session, 1);

        assertThat(session.hasDraft(draftClass())).isFalse();
        assertThat(session.activeScreen()).isNull();
        assertThat(session.activePrompt()).isNull();
        assertThat(session.textHandler).isNull();
        assertThat(session.actions).isEmpty();
        verify(gateway).hideFollowUpMenu(eq(session.player), eq(0));
        verify(session.localization).send(eq("ban-cancelled"), anyMap());
    }

    @Test
    @DisplayName("confirm dismiss -1 hides follow-up and clears UI state")
    void confirmDismiss_hidesFollowUpAndClearsState() {
        banMenu.open(session.player, target);
        menuService.onTextInput(session, "2d");
        menuService.onTextInput(session, "griefing");

        menuService.onMenuOption(session, -1);

        assertThat(session.activeScreen()).isNull();
        assertThat(session.activePrompt()).isNull();
        assertThat(session.textHandler).isNull();
        assertThat(session.actions).isEmpty();
        verify(gateway).hideFollowUpMenu(eq(session.player), eq(0));
        assertThat(session.hasDraft(draftClass())).isTrue();
    }

    private Session session(String uuid, int pid) {
        Player player = Player.create();
        player.con = mock(NetConnection.class);
        player.name = "Admin";

        PlayerData data = new PlayerData(uuid, true);
        data.uuid = uuid;
        data.pid = pid;
        data.discordId = "discord-admin";

        Session session = SessionFixture.create(player, data, menuService);
        Localization localization = session.localization;
        when(localization.t(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        when(localization.t(anyString(), anyMap())).thenAnswer(invocation -> invocation.getArgument(0));
        when(localization.format(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        when(localization.format(anyString(), anyMap())).thenAnswer(invocation -> invocation.getArgument(0));
        when(localization.getLocale()).thenReturn(Locale.US);
        return session;
    }

    private Player target(String uuid) {
        Player player = mock(Player.class);
        when(player.uuid()).thenReturn(uuid);
        when(player.coloredName()).thenReturn("[scarlet]Target");
        when(player.plainName()).thenReturn("Target");
        return player;
    }

    @SuppressWarnings("unchecked")
    private static Class<Object> draftClass() {
        try {
            return (Class<Object>) Class.forName("org.xcore.plugin.ui.menu.BanMenu$BanFlowState");
        } catch (ClassNotFoundException e) {
            throw new AssertionError(e);
        }
    }
}
