package org.xcore.plugin.service;

import io.avaje.inject.BeanScope;
import io.avaje.inject.spi.AvajeModule;
import io.avaje.inject.spi.Builder;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.protocol.generated.messages.chat.ChatMessages.ChatPrivateV1;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.InlineStorageExecutor;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.database.repository.PrivateMessageRepository;
import org.xcore.plugin.localization.Localization;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.PrivateMessage;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.social.friends.FriendService;

import java.util.HashSet;
import java.util.List;

import static java.util.concurrent.CompletableFuture.completedFuture;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class PrivateMessageServiceTest {

    private BeanScope scope;
    private PrivateMessageService privateMessageService;
    private PrivateMessageRepository privateMessageRepository;
    private SessionService sessionService;
    private FindService find;
    private SecurityService securityService;
    private NetworkService networkService;

    @BeforeEach
    void setUp() {
        scope = BeanScope.builder()
                .modules(new PrivateMessageModule())
                .forTesting()
                .mock(PrivateMessageRepository.class)
                .mock(SessionService.class)
                .mock(FindService.class)
                .mock(PlayerDataRepository.class)
                .mock(SecurityService.class)
                .mock(NetworkService.class)
                .mock(FriendService.class)
                .build();

        privateMessageService = scope.get(PrivateMessageService.class);
        privateMessageRepository = scope.get(PrivateMessageRepository.class);
        sessionService = scope.get(SessionService.class);
        find = scope.get(FindService.class);
        securityService = scope.get(SecurityService.class);
        networkService = scope.get(NetworkService.class);
    }

    @AfterEach
    void tearDown() {
        scope.close();
    }

    @Test
    @DisplayName("send saves and updates reply state for valid pid")
    void send_savesAndUpdatesReplyState_forValidPid() {
        Session sender = mockSession("sender-uuid", 10, "Sender");
        when(sessionService.get(sender.data.uuid)).thenReturn(sender);
        PlayerData target = PlayerData.builder().uuid("target-uuid").pid(42).nickname("Target").blockedPrivateUuids(new HashSet<>()).build();

        when(securityService.checkAndNotifyMuted(sender.player)).thenReturn(false);
        when(find.getOrLoadFromDbAsync(42)).thenReturn(completedFuture(target));
        when(privateMessageRepository.countUnreadAsync("target-uuid")).thenReturn(completedFuture(0L));
        when(privateMessageRepository.saveAsync(any(PrivateMessage.class))).thenReturn(completedFuture(true));
        when(sessionService.get("target-uuid")).thenReturn(null);

        boolean result = privateMessageService.send(sender, 42, "hello there").join();

        assertThat(result).isTrue();
        assertThat(sender.lastPrivateTargetPid).isEqualTo(42);
        assertThat(sender.lastPrivateMessageAt).isGreaterThan(0L);
        var transportEvent = org.mockito.ArgumentCaptor.forClass(ChatPrivateV1.class);
        verify(privateMessageRepository).saveAsync(any(PrivateMessage.class));
        verify(sender.locale()).send(eq("private-message-sent"), anyMap());
        verify(networkService).post(transportEvent.capture());
        assertThat(transportEvent.getValue().server()).isEqualTo("mini-pvp");
    }

    @Test
    @DisplayName("send does nothing when the sender left while the target was looked up")
    void send_doesNothing_whenSenderLeftDuringLookup() {
        Session sender = mockSession("sender-uuid", 10, "Sender");
        PlayerData target = PlayerData.builder().uuid("target-uuid").pid(42).nickname("Target").blockedPrivateUuids(new HashSet<>()).build();
        when(securityService.checkAndNotifyMuted(sender.player)).thenReturn(false);
        when(find.getOrLoadFromDbAsync(42)).thenReturn(completedFuture(target));
        when(privateMessageRepository.countUnreadAsync("target-uuid")).thenReturn(completedFuture(0L));

        boolean result = privateMessageService.send(sender, 42, "hello there").join();

        assertThat(result).isFalse();
        verify(privateMessageRepository, never()).saveAsync(any());
        verify(sender.locale(), never()).send(anyString(), anyMap());
    }

    @Test
    @DisplayName("send rejects self messages")
    void send_rejectsSelfMessages() {
        Session sender = mockSession("same-uuid", 5, "Sender");
        when(sessionService.get(sender.data.uuid)).thenReturn(sender);
        PlayerData target = PlayerData.builder().uuid("same-uuid").pid(5).nickname("Sender").blockedPrivateUuids(new HashSet<>()).build();

        when(securityService.checkAndNotifyMuted(sender.player)).thenReturn(false);
        when(find.getOrLoadFromDbAsync(5)).thenReturn(completedFuture(target));

        boolean result = privateMessageService.send(sender, 5, "hello").join();

        assertThat(result).isFalse();
        verify(sender.locale()).send(eq("error-private-message-self"), anyMap());
        verify(privateMessageRepository, never()).saveAsync(any());
    }

    @Test
    @DisplayName("send rejects when recipient blocked sender")
    void send_rejectsWhenRecipientBlockedSender() {
        Session sender = mockSession("sender-uuid", 1, "Sender");
        when(sessionService.get(sender.data.uuid)).thenReturn(sender);
        var blocked = new HashSet<String>();
        blocked.add("sender-uuid");
        PlayerData target = PlayerData.builder().uuid("target-uuid").pid(6).nickname("Target").blockedPrivateUuids(blocked).build();

        when(securityService.checkAndNotifyMuted(sender.player)).thenReturn(false);
        when(find.getOrLoadFromDbAsync(6)).thenReturn(completedFuture(target));

        boolean result = privateMessageService.send(sender, 6, "hello").join();

        assertThat(result).isFalse();
        verify(sender.locale()).send(eq("error-private-message-target-unavailable"), anyMap());
        verify(privateMessageRepository, never()).saveAsync(any());
    }

    @Test
    @DisplayName("send returns false when persistence fails")
    void send_returnsFalse_whenPersistenceFails() {
        Session sender = mockSession("sender-uuid", 10, "Sender");
        when(sessionService.get(sender.data.uuid)).thenReturn(sender);
        PlayerData target = PlayerData.builder().uuid("target-uuid").pid(42).nickname("Target").blockedPrivateUuids(new HashSet<>()).build();

        when(securityService.checkAndNotifyMuted(sender.player)).thenReturn(false);
        when(find.getOrLoadFromDbAsync(42)).thenReturn(completedFuture(target));
        when(privateMessageRepository.countUnreadAsync("target-uuid")).thenReturn(completedFuture(0L));
        when(privateMessageRepository.saveAsync(any(PrivateMessage.class))).thenReturn(completedFuture(false));

        boolean result = privateMessageService.send(sender, 42, "hello there").join();

        assertThat(result).isFalse();
        verify(sender.locale()).send(eq("error-processing-request"), anyMap());
        verify(sender.locale(), never()).send(eq("private-message-sent"), anyMap());
        verify(networkService, never()).post(any());
    }

    @Test
    @DisplayName("send does not publish cross-server event when recipient is local")
    void send_doesNotPublishCrossServerEvent_whenRecipientIsLocal() {
        Session sender = mockSession("sender-uuid", 10, "Sender");
        when(sessionService.get(sender.data.uuid)).thenReturn(sender);
        Session recipient = mockSession("target-uuid", 42, "Target");
        PlayerData target = PlayerData.builder().uuid("target-uuid").pid(42).nickname("Target").blockedPrivateUuids(new HashSet<>()).build();

        when(securityService.checkAndNotifyMuted(sender.player)).thenReturn(false);
        when(find.getOrLoadFromDbAsync(42)).thenReturn(completedFuture(target));
        when(privateMessageRepository.countUnreadAsync("target-uuid")).thenReturn(completedFuture(0L));
        when(privateMessageRepository.saveAsync(any(PrivateMessage.class))).thenReturn(completedFuture(true));
        when(sessionService.get("target-uuid")).thenReturn(recipient);

        boolean result = privateMessageService.send(sender, 42, "hello there").join();

        assertThat(result).isTrue();
        verify(networkService, never()).post(any());
    }

    @Test
    @DisplayName("reply falls back to repository latest correspondent")
    void reply_fallsBackToRepositoryLatestCorrespondent() {
        Session sender = mockSession("sender-uuid", 10, "Sender");
        when(sessionService.get(sender.data.uuid)).thenReturn(sender);
        PrivateMessage latest = PrivateMessage.builder()
                .id(new ObjectId())
                .fromUuid("other-uuid")
                .fromPid(88)
                .fromName("Other")
                .toUuid("sender-uuid")
                .toPid(10)
                .message("hi")
                .build();
        PlayerData target = PlayerData.builder().uuid("other-uuid").pid(88).nickname("Other").blockedPrivateUuids(new HashSet<>()).build();

        when(privateMessageRepository.findLatestConversationMessage("sender-uuid")).thenReturn(latest);
        when(sessionService.getOrLoadFromDbAsync("other-uuid")).thenReturn(completedFuture(target));
        when(securityService.checkAndNotifyMuted(sender.player)).thenReturn(false);
        when(privateMessageRepository.countUnreadAsync("other-uuid")).thenReturn(completedFuture(0L));
        when(privateMessageRepository.saveAsync(any(PrivateMessage.class))).thenReturn(completedFuture(true));
        when(sessionService.get("other-uuid")).thenReturn(null);

        boolean result = privateMessageService.reply(sender, "reply text").join();

        assertThat(result).isTrue();
        assertThat(sender.lastPrivateTargetPid).isEqualTo(88);
        verify(privateMessageRepository).saveAsync(any(PrivateMessage.class));
    }

    @Test
    @DisplayName("block adds target uuid and unblock removes it")
    void block_addsTargetUuid_andUnblockRemovesIt() {
        Session sender = mockSession("sender-uuid", 10, "Sender");
        when(sessionService.get(sender.data.uuid)).thenReturn(sender);
        PlayerData target = PlayerData.builder().uuid("target-uuid").pid(7).nickname("Target").build();

        when(find.getOrLoadFromDbAsync(7)).thenReturn(completedFuture(target));

        boolean blocked = privateMessageService.block(sender, 7).join();
        boolean unblocked = privateMessageService.unblock(sender, 7).join();

        assertThat(blocked).isTrue();
        assertThat(unblocked).isTrue();
        assertThat(sender.data.blockedPrivateUuids).doesNotContain("target-uuid");
        var players = scope.get(PlayerDataRepository.class);
        verify(players).addBlockedPrivateUuidAsync("sender-uuid", "target-uuid");
        verify(players).removeBlockedPrivateUuidAsync("sender-uuid", "target-uuid");
        verify(scope.get(FriendService.class)).forget(eq(sender.data), any(), eq(target));
        verify(sender.locale()).send(eq("private-message-block-success"), anyMap());
        verify(sender.locale()).send(eq("private-message-unblock-success"), anyMap());
    }

    @Test
    void messageLookupRejectsForeignAndDeletedMessages() {
        ObjectId id = new ObjectId();
        var foreign = PrivateMessage.builder().toUuid("other").build();
        var deleted = PrivateMessage.builder().toUuid("target").recipientDeleted(true).build();
        when(privateMessageRepository.findByIdAsync(id)).thenReturn(completedFuture(foreign), completedFuture(deleted));
        assertThat(privateMessageService.getMessage(id, "target").toCompletableFuture().join()).isNull();
        assertThat(privateMessageService.getMessage(id, "target").toCompletableFuture().join()).isNull();
    }

    @Test
    void lostReadRaceRechecksWhetherMessageStillExists() {
        var message = PrivateMessage.builder().id(new ObjectId()).toUuid("viewer").build();
        when(privateMessageRepository.markReadAsync(eq(message.id), eq("viewer"), anyLong()))
                .thenReturn(completedFuture(false));
        when(privateMessageRepository.findByIdAsync(message.id)).thenReturn(completedFuture(null));
        assertThat(privateMessageService.markRead(message, "viewer").toCompletableFuture().join()).isNull();
    }

    @Test
    void inboxClampsPageBeforeQueryingMessages() {
        int limit = scope.get(TomlSecretsConfig.class).pagination.privateMessagesPerPage;
        when(privateMessageRepository.countInboxAsync("target")).thenReturn(completedFuture(limit + 1L));
        when(privateMessageRepository.findInboxAsync("target", limit, limit)).thenReturn(completedFuture(List.of()));
        when(privateMessageRepository.countUnreadAsync("target")).thenReturn(completedFuture(3L));
        var page = privateMessageService.inbox("target", 99).toCompletableFuture().join();
        assertThat(page).isEqualTo(new PrivateMessageService.InboxPage(2, 2, 3, List.of()));
    }

    @Test
    @DisplayName("listBlocked resolves uuids through SessionService")
    void listBlocked_resolvesUuidsThroughSessionService() {
        Session sender = mockSession("sender-uuid", 10, "Sender");
        when(sessionService.get(sender.data.uuid)).thenReturn(sender);
        sender.data.blockedPrivateUuids.add("uuid-b");
        sender.data.blockedPrivateUuids.add("uuid-a");

        when(sessionService.getOrLoadFromDbAsync("uuid-a")).thenReturn(completedFuture(PlayerData.builder().uuid("uuid-a").pid(1).nickname("A").build()));
        when(sessionService.getOrLoadFromDbAsync("uuid-b")).thenReturn(completedFuture(PlayerData.builder().uuid("uuid-b").pid(2).nickname("B").build()));

        List<PlayerData> blocked = privateMessageService.listBlocked(sender).toCompletableFuture().join();

        assertThat(blocked).extracting(data -> data.pid).containsExactly(1, 2);
    }

    @Test
    @DisplayName("parseMenuPid accepts plain ids, hash ids and negative ids")
    void parseMenuPid_acceptsPlainIdsAndHashIds() {
        assertThat(privateMessageService.parseMenuPid("15")).isEqualTo(15);
        assertThat(privateMessageService.parseMenuPid("#16")).isEqualTo(16);
        assertThat(privateMessageService.parseMenuPid("#-17")).isEqualTo(-17);
        assertThat(privateMessageService.parseMenuPid("bad")).isNull();
    }

    private static Session mockSession(String uuid, int pid, String nickname) {
        Session session = mock(Session.class);
        session.data = PlayerData.builder()
                .uuid(uuid)
                .pid(pid)
                .nickname(nickname)
                .blockedPrivateUuids(new HashSet<>())
                .build();
        session.player = mock(mindustry.gen.Player.class);
        when(session.player.uuid()).thenReturn(uuid);
        when(session.player.coloredName()).thenReturn(nickname);
        when(session.player.plainName()).thenReturn(nickname);
        Localization localization = mock(Localization.class);
        when(session.locale()).thenReturn(localization);
        return session;
    }

    private static TomlXcoreConfig config(String serverName) {
        TomlXcoreConfig config = new TomlXcoreConfig();
        config.server.name = serverName;
        return config;
    }

    private static final class PrivateMessageModule implements AvajeModule {
        @Override
        public Class<?>[] classes() {
            return new Class<?>[]{PrivateMessageService.class, TomlSecretsConfig.class, TomlXcoreConfig.class};
        }

        @Override
        public void build(Builder builder) {
            if (builder.isBeanAbsent(TomlSecretsConfig.class)) {
                builder.register(new TomlSecretsConfig());
            }
            if (builder.isBeanAbsent(TomlXcoreConfig.class)) {
                builder.register(config("mini-pvp"));
            }
            if (builder.isBeanAbsent(PrivateMessageService.class)) {
                builder.register(new PrivateMessageService(
                        builder.get(PrivateMessageRepository.class),
                        builder.get(SessionService.class),
                        builder.get(FindService.class),
                        builder.get(PlayerDataRepository.class),
                        builder.get(SecurityService.class),
                        builder.get(NetworkService.class),
                        builder.get(TomlXcoreConfig.class),
                        builder.get(TomlSecretsConfig.class),
                        new Async(InlineStorageExecutor.create(), Runnable::run),
                        builder.get(FriendService.class)
                ));
            }
        }
    }
}
