package org.xcore.plugin.service.moderation;

import io.avaje.inject.BeanScope;
import io.avaje.inject.spi.AvajeModule;
import io.avaje.inject.spi.Builder;
import mindustry.Vars;
import mindustry.core.NetServer;
import mindustry.net.Administration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages.ModerationAuditAppendedV1;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages.ModerationBanCreatedV1;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages.ModerationKickBannedCommandV1;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages.ModerationMuteCreatedV1;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages.ModerationPardonCommandV1;
import org.xcore.protocol.generated.shared.ActorRefV1ActorType;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.concurrent.DeferredStorageExecutor;
import org.xcore.plugin.concurrent.InlineStorageExecutor;
import org.xcore.plugin.database.repository.BanDataRepository;
import org.xcore.plugin.database.repository.MuteDataRepository;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.model.AuditAction;
import org.xcore.plugin.model.AuditActor;
import org.xcore.plugin.model.AuditActorType;
import org.xcore.plugin.model.AuditOrigin;
import org.xcore.plugin.model.AuditRecord;
import org.xcore.plugin.model.AuditTarget;
import org.xcore.plugin.model.BanData;
import org.xcore.plugin.model.MuteData;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.service.TimeService;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.service.SecurityService;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ModerationServiceAvajeTest {

    private BeanScope scope;
    private ModerationService moderationService;
    private NetServer previousNetServer;

    private PlayerDataRepository playerDataRepository;
    private BanDataRepository banDataRepository;
    private MuteDataRepository muteDataRepository;
    private SessionService sessionService;
    private NetworkService network;
    private TimeService time;
    private AuditService auditService;
    private TomlXcoreConfig config;
    private Administration admins;

    @BeforeEach
    void setUp() {
        previousNetServer = Vars.netServer;
        admins = org.mockito.Mockito.mock(Administration.class);
        var netServer = org.mockito.Mockito.mock(NetServer.class);
        netServer.admins = admins;
        Vars.netServer = netServer;

        // We intentionally avoid @InjectTest/TestBeanScope here because global test scope
        // would bootstrap the full Xcore module graph and fail on Vars.dataDirectory.
        // This local module keeps the Avaje context minimal and deterministic.
        scope = BeanScope.builder()
                .modules(new ModerationServiceModule())
                .forTesting()
                .mock(PlayerDataRepository.class)
                .mock(BanDataRepository.class)
                .mock(MuteDataRepository.class)
                .mock(SessionService.class)
                .mock(NetworkService.class)
                .mock(TimeService.class)
                .mock(AuditService.class)
                .build();

        moderationService = scope.get(ModerationService.class);
        playerDataRepository = scope.get(PlayerDataRepository.class);
        banDataRepository = scope.get(BanDataRepository.class);
        muteDataRepository = scope.get(MuteDataRepository.class);
        sessionService = scope.get(SessionService.class);
        network = scope.get(NetworkService.class);
        time = scope.get(TimeService.class);
        auditService = scope.get(AuditService.class);
        config = scope.get(TomlXcoreConfig.class);
        when(banDataRepository.nextBanId()).thenReturn(1234);

        when(auditService.append(any())).thenReturn(org.xcore.plugin.model.AuditAppendResult.success(
                validAuditRecord()
        ));
    }

    @AfterEach
    void tearDown() {
        scope.close();
        Vars.netServer = previousNetServer;
    }

    @Test
    @DisplayName("banUuidOrIp fails when both UUID and IP are missing")
    void tempBanFailsWithoutIdentifiers() {
        var result = moderationService.banUuidOrIp(null, null, "name", ModerationActor.of("admin", null), "reason", Duration.ofMinutes(10)).join();

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessage()).contains("Either UUID or IP must be provided");
        verifyNoInteractions(banDataRepository, network);
    }

    @Test
    @DisplayName("banUuidOrIp saves ban and posts kick with defaults")
    void tempBanSuccess() {
        var duration = Duration.ofHours(2);
        var before = Instant.now();
        when(banDataRepository.save(any())).thenReturn(true);

        var result = moderationService.banUuidOrIp("uuid-1", "1.2.3.4", null, ModerationActor.of("admin", "12345"), null, duration).join();

        var after = Instant.now();
        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getData()).isPresent();
        assertThat(result.getData().orElseThrow().getName()).isEqualTo("Unknown");
        assertThat(result.getData().orElseThrow().getReason()).isEqualTo("Not Specified");

        var order = inOrder(banDataRepository, auditService, network);
        order.verify(banDataRepository).save(any(BanData.class));
        order.verify(auditService).append(any());
        order.verify(network).post(argThat(event ->
                event instanceof ModerationBanCreatedV1 canonical
                        && ModerationMessages.ModerationBanCreatedV1.MESSAGE_TYPE.equals(ModerationBanCreatedV1.MESSAGE_TYPE)
                        && ModerationMessages.ModerationBanCreatedV1.MESSAGE_VERSION == ModerationBanCreatedV1.MESSAGE_VERSION
                        && canonical.target() != null
                        && "uuid-1".equals(canonical.target().playerUuid())
                        && "Unknown".equals(canonical.target().playerName())
                        && "1.2.3.4".equals(canonical.target().ip())
                        && canonical.actor() != null
                        && "admin".equals(canonical.actor().actorName())
                        && "12345".equals(canonical.actor().actorDiscordId())
                        && ActorRefV1ActorType.DISCORD == canonical.actor().actorType()
                        && "Not Specified".equals(canonical.reason())
                        && canonical.expiration() != null
                        && !canonical.expiration().permanent()
                        && "test-server".equals(canonical.server())
                        && canonical.occurredAt() != null));
        order.verify(network).post(argThat(event ->
                event instanceof ModerationAuditAppendedV1 auditEvent
                        && ModerationMessages.ModerationAuditAppendedV1.MESSAGE_TYPE.equals(ModerationAuditAppendedV1.MESSAGE_TYPE)
                        && "test-server".equals(auditEvent.server())));
        order.verify(network).post(argThat(event ->
                event instanceof ModerationKickBannedCommandV1 kick
                        && ModerationMessages.ModerationKickBannedCommandV1.MESSAGE_TYPE.equals(ModerationKickBannedCommandV1.MESSAGE_TYPE)
                        && "uuid-1".equals(kick.target().playerUuid())
                        && "Unknown".equals(kick.target().playerName())
                        && "1.2.3.4".equals(kick.target().ip())
                        && "test-server".equals(kick.server())
                        && kick.requestedAt() != null));

        verify(banDataRepository).save(argThat(ban ->
                "uuid-1".equals(ban.getUuid())
                        && "1.2.3.4".equals(ban.getIp())
                        && "Unknown".equals(ban.getName())));
    }

    @Test
    @DisplayName("banUuidOrIp supports IP-only kick and audit targets")
    void tempBanIpOnlyTargetSuccess() {
        when(banDataRepository.save(any())).thenReturn(true);
        when(auditService.append(any())).thenReturn(org.xcore.plugin.model.AuditAppendResult.success(
                validAuditRecord(null, "Unknown", "1.2.3.4")
        ));

        var result = moderationService.banUuidOrIp(null, "1.2.3.4", null, ModerationActor.of("admin", null), null, Duration.ofMinutes(30)).join();

        assertThat(result.isSuccess()).isTrue();
        verify(network, never()).post(argThat(event -> event instanceof ModerationBanCreatedV1));
        verify(network).post(argThat(event ->
                event instanceof ModerationAuditAppendedV1 audit
                        && audit.target() != null
                        && audit.target().playerUuid() == null
                        && "1.2.3.4".equals(audit.target().ip())));
        verify(network).post(argThat(event ->
                event instanceof ModerationKickBannedCommandV1 kick
                        && kick.target() != null
                        && kick.target().playerUuid() == null
                        && "1.2.3.4".equals(kick.target().ip())));
    }

    @Test
    @DisplayName("banUuidOrIp fails when ban persistence fails")
    void tempBanFailsWhenSaveFails() {
        when(banDataRepository.save(any())).thenReturn(false);

        var result = moderationService.banUuidOrIp("uuid-1", null, "name", ModerationActor.of("admin", null), "reason", Duration.ofMinutes(10)).join();

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessage()).contains("Failed to save ban");
        verify(banDataRepository).save(any(BanData.class));
        verifyNoInteractions(network, auditService);
    }

    @Test
    @DisplayName("banUuidOrIp still succeeds when audit append fails after ban persistence")
    void tempBanAuditFailureDoesNotFlipResultToFailure() {
        when(banDataRepository.save(any())).thenReturn(true);
        when(auditService.append(any())).thenReturn(org.xcore.plugin.model.AuditAppendResult.failure("boom"));

        var result = moderationService.banUuidOrIp("uuid-1", "1.2.3.4", "name", ModerationActor.of("admin", null), "reason", Duration.ofMinutes(10)).join();

        assertThat(result.isSuccess()).isTrue();
        verify(network).post(argThat(event -> event instanceof ModerationBanCreatedV1));
        verify(network, never()).post(argThat(event -> event instanceof ModerationAuditAppendedV1));
        verify(network).post(argThat(event -> event instanceof ModerationKickBannedCommandV1));
    }

    @Test
    @DisplayName("unbanUuidOrIp fails when both UUID and IP are missing")
    void tempUnbanFailsWithoutIdentifiers() {
        var result = moderationService.unbanUuidOrIp(null, null, ModerationActor.of("console", null)).join();

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessage()).contains("Either UUID or IP must be provided");
        verifyNoInteractions(banDataRepository);
    }

    @Test
    @DisplayName("unbanUuidOrIp deletes ban by provided identifiers")
    void tempUnbanSuccess() {
        when(banDataRepository.delete("uuid-2", null)).thenReturn(true);

        var result = moderationService.unbanUuidOrIp("uuid-2", null, ModerationActor.of("console", null)).join();

        assertThat(result.isSuccess()).isTrue();
        verify(network).post(argThat(event ->
                event instanceof ModerationAuditAppendedV1 auditEvent
                        && ModerationMessages.ModerationAuditAppendedV1.MESSAGE_TYPE.equals(ModerationAuditAppendedV1.MESSAGE_TYPE)));
        verify(network).post(argThat(event ->
                event instanceof ModerationPardonCommandV1 pardon
                        && ModerationMessages.ModerationPardonCommandV1.MESSAGE_TYPE.equals(ModerationPardonCommandV1.MESSAGE_TYPE)
                        && "uuid-2".equals(pardon.target().playerUuid())
                        && "Unknown".equals(pardon.target().playerName())
                        && "test-server".equals(pardon.server())));
        verify(banDataRepository).delete("uuid-2", null);
    }

    @Test
    @DisplayName("unbanUuidOrIp supports IP-only pardon and audit targets")
    void tempUnbanIpOnlySuccess() {
        when(banDataRepository.delete(null, "1.2.3.4")).thenReturn(true);
        when(auditService.append(any())).thenReturn(org.xcore.plugin.model.AuditAppendResult.success(
                validAuditRecord(null, "Unknown", "1.2.3.4")
        ));

        var result = moderationService.unbanUuidOrIp(null, "1.2.3.4", ModerationActor.of("console", null)).join();

        assertThat(result.isSuccess()).isTrue();
        verify(network).post(argThat(event ->
                event instanceof ModerationAuditAppendedV1 audit
                        && audit.target() != null
                        && audit.target().playerUuid() == null
                        && "1.2.3.4".equals(audit.target().ip())));
        verify(network).post(argThat(event ->
                event instanceof ModerationPardonCommandV1 pardon
                        && pardon.target() != null
                        && pardon.target().playerUuid() == null
                        && "1.2.3.4".equals(pardon.target().ip())
                        && "test-server".equals(pardon.server())));
        verify(banDataRepository).delete(null, "1.2.3.4");
    }

    @Test
    @DisplayName("releaseBanIp takes the IP off one ban, keeps its UUID and leaves a NOTE audit")
    void releaseBanIpKeepsUuid() {
        BanData ban = BanData.builder().banId(77).pid(236645).uuid("uuid-77").ip("10.0.0.7")
                .name("Banned").reason("griefing").build();
        when(banDataRepository.findByBanId(77)).thenReturn(ban);
        when(banDataRepository.releaseIp(77, "10.0.0.7", "uuid-77")).thenReturn(true);

        var result = moderationService.releaseBanIp(77, ModerationActor.of("admin", "123")).join();

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getData()).get().satisfies(release -> {
            assertThat(release.ban().uuid).isEqualTo("uuid-77");
            assertThat(release.ban().ip).isNull();
            assertThat(release.ip()).isEqualTo("10.0.0.7");
            assertThat(release.otherBanIds()).isEmpty();
        });
        verify(banDataRepository).releaseIp(77, "10.0.0.7", "uuid-77");
        verify(banDataRepository, never()).delete(any(), any());
        verify(auditService).append(argThat(command ->
                command.action() == AuditAction.NOTE
                        && "uuid-77".equals(command.target().uuid)
                        && "10.0.0.7".equals(command.target().ipSnapshot)
                        && "griefing".equals(command.reason())
                        && "77".equals(command.details().extra.get("ban_id"))
                        && ModerationService.BAN_IP_RELEASED_KIND.equals(command.details().extra.get("kind"))));
        verify(network).post(argThat(event -> event instanceof ModerationAuditAppendedV1));
        // The account is still banned: no pardon goes out to the servers.
        verify(network, never()).post(argThat(event -> event instanceof ModerationPardonCommandV1));
    }

    @Test
    @DisplayName("releaseBanIp refuses a missing ban, a ban without IP and an IP-only ban")
    void releaseBanIpRefusals() {
        when(banDataRepository.findByBanId(1)).thenReturn(null);
        when(banDataRepository.findByBanId(2)).thenReturn(BanData.builder().banId(2).uuid("uuid-2").build());
        when(banDataRepository.findByBanId(3)).thenReturn(BanData.builder().banId(3).uuid("").ip("10.0.0.3").build());

        assertThat(moderationService.releaseBanIp(1, ModerationActor.of("admin", null)).join().getMessage())
                .contains(ModerationService.BAN_NOT_FOUND_MESSAGE);
        assertThat(moderationService.releaseBanIp(2, ModerationActor.of("admin", null)).join().getMessage())
                .contains(ModerationService.BAN_HAS_NO_IP_MESSAGE);
        assertThat(moderationService.releaseBanIp(3, ModerationActor.of("admin", null)).join().getMessage())
                .contains(ModerationService.BAN_HAS_NO_UUID_MESSAGE);
        verify(banDataRepository, never()).releaseIp(org.mockito.ArgumentMatchers.anyInt(), any(), any());
        verifyNoInteractions(auditService);
    }

    @Test
    @DisplayName("releaseBanIp names the other active bans that still hold the IP")
    void releaseBanIpReportsOtherBans() {
        when(banDataRepository.findByBanId(71)).thenReturn(
                BanData.builder().banId(71).uuid("uuid-a").ip("10.0.0.1").name("A").build());
        when(banDataRepository.releaseIp(71, "10.0.0.1", "uuid-a")).thenReturn(true);
        when(banDataRepository.activeBanIdsWithIp("10.0.0.1", 71))
                .thenReturn(new java.util.ArrayList<>(java.util.Arrays.asList(72, null)));

        var result = moderationService.releaseBanIp(71, ModerationActor.of("admin", null)).join();

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getData().get().otherBanIds()).containsExactly(72, null);
        assertThat(result.getMessage()).get().asString().contains("still banned by B-72, B-?");
    }

    @Test
    @DisplayName("releaseBanIp still reports a done release when the lookup of other bans fails")
    void releaseBanIpLookupFailure() {
        when(banDataRepository.findByBanId(71)).thenReturn(
                BanData.builder().banId(71).uuid("uuid-a").ip("10.0.0.1").name("A").build());
        when(banDataRepository.releaseIp(71, "10.0.0.1", "uuid-a")).thenReturn(true);
        when(banDataRepository.activeBanIdsWithIp("10.0.0.1", 71)).thenThrow(new IllegalStateException("db"));

        var result = moderationService.releaseBanIp(71, ModerationActor.of("admin", null)).join();

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getData().get().otherBanIds()).isEmpty();
        verify(auditService).append(any());
    }

    @Test
    @DisplayName("releaseBanIp treats an expired ban as gone")
    void releaseBanIpExpired() {
        when(banDataRepository.findByBanId(9)).thenReturn(BanData.builder().banId(9).uuid("uuid-9")
                .ip("10.0.0.9").expireDate(Instant.now().minusSeconds(60)).build());

        assertThat(moderationService.releaseBanIp(9, ModerationActor.of("admin", null)).join().getMessage())
                .contains(ModerationService.BAN_NOT_FOUND_MESSAGE);
        verify(banDataRepository, never()).releaseIp(org.mockito.ArgumentMatchers.anyInt(), any(), any());
    }

    @Test
    @DisplayName("releaseBanIp fails without an audit when the ban changed before the write")
    void releaseBanIpLostRace() {
        when(banDataRepository.findByBanId(5)).thenReturn(
                BanData.builder().banId(5).uuid("uuid-5").ip("10.0.0.5").build());
        when(banDataRepository.releaseIp(5, "10.0.0.5", "uuid-5")).thenReturn(false);

        assertThat(moderationService.releaseBanIp(5, ModerationActor.of("admin", null)).join().isSuccess()).isFalse();
        verifyNoInteractions(auditService);
    }

    @Test
    @DisplayName("parseBanId reads B-123, b123 and 123, and leaves #123 to player IDs")
    void parseBanId() {
        assertThat(ModerationService.parseBanId("B-123")).isEqualTo(123);
        assertThat(ModerationService.parseBanId(" b123 ")).isEqualTo(123);
        assertThat(ModerationService.parseBanId("#123")).isNull();
        assertThat(ModerationService.parseBanId("123")).isEqualTo(123);
        assertThat(ModerationService.parseBanId("B-0")).isNull();
        assertThat(ModerationService.parseBanId("-5")).isNull();
        assertThat(ModerationService.parseBanId("abc")).isNull();
        assertThat(ModerationService.parseBanId("9999999999")).isNull();
        assertThat(ModerationService.parseBanId(null)).isNull();
    }

    @Test
    @DisplayName("unbanUuidOrIp still succeeds when audit append fails after delete")
    void tempUnbanAuditFailureDoesNotFlipResultToFailure() {
        when(banDataRepository.delete("uuid-2", null)).thenReturn(true);
        when(auditService.append(any())).thenReturn(org.xcore.plugin.model.AuditAppendResult.failure("boom"));

        var result = moderationService.unbanUuidOrIp("uuid-2", null, ModerationActor.of("console", null)).join();

        assertThat(result.isSuccess()).isTrue();
        verify(network, never()).post(argThat(event -> event instanceof ModerationAuditAppendedV1));
        verify(network).post(argThat(event -> event instanceof ModerationPardonCommandV1));
    }

    @Test
    @DisplayName("unbanUuidOrIp fails when ban delete does not remove anything")
    void tempUnbanFailsWhenDeleteFails() {
        when(banDataRepository.delete("uuid-2", null)).thenReturn(false);

        var result = moderationService.unbanUuidOrIp("uuid-2", null, ModerationActor.of("console", null)).join();

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessage()).contains("Failed to delete ban");
    }

    @Test
    @DisplayName("ban fails when player is not found")
    void banById_notFound_returnsFailure() {
        when(playerDataRepository.findByPid(404)).thenReturn(null);

        var result = moderationService.ban(() -> playerDataRepository.findByPid(404), ModerationActor.of("admin", null), "reason", Duration.ofMinutes(10), true).join();

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessage()).contains("Player not found");
        verifyNoInteractions(banDataRepository, network);
    }

    @Test
    @DisplayName("unban fails when player is not found")
    void unbanById_notFound_returnsFailure() {
        when(playerDataRepository.findByPid(405)).thenReturn(null);

        var result = moderationService.unban(() -> playerDataRepository.findByPid(405), ModerationActor.of("admin", "123")).join();

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessage()).contains("Player not found");
        verify(banDataRepository, never()).delete(any(), any());
    }

    @Test
    @DisplayName("mute fails when player is not found")
    void muteByIdPlayerNotFound() {
        when(sessionService.getOrLoadFromDb(100)).thenReturn(null);

        var result = moderationService.mute(() -> sessionService.getOrLoadFromDb(100), ModerationActor.of("admin", null), "reason", Duration.ofMinutes(30)).join();

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessage()).contains("Player not found");
        verifyNoInteractions(muteDataRepository, network);
    }

    @Test
    @DisplayName("A console command relayed from another server is audited as that console, not as a player or the local one")
    void muteById_remoteConsole_auditActor() {
        var target = PlayerData.builder()
                .uuid("uuid-3")
                .nickname("Target")
                .build();
        when(sessionService.getOrLoadFromDb(7)).thenReturn(target);
        when(muteDataRepository.save(any())).thenReturn(true);

        var result = moderationService.mute(() -> sessionService.getOrLoadFromDb(7), ModerationActor.of("remote-console@hub", null), null, Duration.ofMinutes(15)).join();

        assertThat(result.isSuccess()).isTrue();
        verify(auditService).append(argThat(command ->
                command.actor().type == org.xcore.plugin.model.AuditActorType.SERVER_CONSOLE
                        && "remote-console@hub".equals(command.actor().id)
                        && "remote-console@hub".equals(command.actor().nameSnapshot)
                        && "hub".equals(command.actor().serverId)
                        && command.origin().channel == org.xcore.plugin.model.AuditOriginChannel.SERVER_CONSOLE));
    }

    @Test
    @DisplayName("A kick from the admin menu is audited as the admin, in game")
    void recordKick_auditsTheAdmin() {
        moderationService.recordKick("uuid-3", 7, "Target", ModerationActor.of("Admin", "769"));

        verify(auditService).append(argThat(command ->
                command.action() == org.xcore.plugin.model.AuditAction.KICK
                        && "uuid-3".equals(command.target().uuid)
                        && Integer.valueOf(7).equals(command.target().pid)
                        && "769".equals(command.actor().id)
                        && "769".equals(command.actor().discordId)
                        && command.origin().channel == org.xcore.plugin.model.AuditOriginChannel.IN_GAME));
    }

    @Test
    @DisplayName("A ban whose audit row cannot be saved is still a ban")
    void ban_survivesAuditFailure() {
        when(banDataRepository.save(any())).thenReturn(true);
        when(auditService.append(any())).thenThrow(new IllegalStateException("mongo down"));

        var result = moderationService.banUuidOrIp("uuid-1", "1.2.3.4", null, ModerationActor.of("Admin", "769"), "grief", Duration.ofDays(1)).join();

        assertThat(result.isSuccess()).isTrue();
        verify(network, atLeastOnce()).post(argThat(event -> event instanceof ModerationBanCreatedV1));
    }

    @Test
    @DisplayName("mute stores mute and posts event")
    void muteByIdSuccess() {
        var target = PlayerData.builder()
                .uuid("uuid-3")
                .nickname("Target")
                .build();
        when(sessionService.getOrLoadFromDb(7)).thenReturn(target);
        when(muteDataRepository.save(any())).thenReturn(true);
        var duration = Duration.ofMinutes(15);
        var before = Instant.now();

        var result = moderationService.mute(() -> sessionService.getOrLoadFromDb(7), ModerationActor.of("admin", "777"), null, duration).join();

        var after = Instant.now();
        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getData()).isPresent();

        verify(muteDataRepository).save(argThat(mute ->
                "uuid-3".equals(mute.getUuid())
                        && "Target".equals(mute.getName())
                        && "admin".equals(mute.getAdminName())
                        && "777".equals(mute.getAdminDiscordId())
                        && "Not Specified".equals(mute.getReason())
                        && !mute.getExpireDate().isBefore(before.plus(duration))
                        && !mute.getExpireDate().isAfter(after.plus(duration))));

        var order = inOrder(muteDataRepository, network);
        order.verify(muteDataRepository).save(any(MuteData.class));
        verify(auditService).append(any());
        order.verify(network).post(argThat(event ->
                event instanceof ModerationMuteCreatedV1 mute
                        && ModerationMessages.ModerationMuteCreatedV1.MESSAGE_TYPE.equals(ModerationMuteCreatedV1.MESSAGE_TYPE)
                        && "uuid-3".equals(mute.target().playerUuid())
                        && "Target".equals(mute.target().playerName())
                        && "admin".equals(mute.actor().actorName())
                        && "777".equals(mute.actor().actorDiscordId())
                        && "Not Specified".equals(mute.reason())
                        && mute.expiration() != null
                        && !mute.expiration().permanent()
                        && "test-server".equals(mute.server())
                        && mute.occurredAt() != null));
        order.verify(network).post(argThat(event ->
                event instanceof ModerationAuditAppendedV1 auditEvent
                        && ModerationMessages.ModerationAuditAppendedV1.MESSAGE_TYPE.equals(ModerationAuditAppendedV1.MESSAGE_TYPE)));
    }

    @Test
    @DisplayName("mute fails when mute persistence fails")
    void muteByIdFailsWhenSaveFails() {
        var target = PlayerData.builder()
                .uuid("uuid-3")
                .nickname("Target")
                .build();
        when(sessionService.getOrLoadFromDb(7)).thenReturn(target);
        when(muteDataRepository.save(any())).thenReturn(false);

        var result = moderationService.mute(() -> sessionService.getOrLoadFromDb(7), ModerationActor.of("admin", null), null, Duration.ofMinutes(15)).join();

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessage()).contains("Failed to save mute");
        verifyNoInteractions(network, auditService);
    }

    @Test
    @DisplayName("mute still succeeds when audit append fails after mute persistence")
    void muteByIdAuditFailureDoesNotFlipResultToFailure() {
        var target = PlayerData.builder().uuid("uuid-3").nickname("Target").build();
        when(sessionService.getOrLoadFromDb(7)).thenReturn(target);
        when(muteDataRepository.save(any())).thenReturn(true);
        when(auditService.append(any())).thenReturn(org.xcore.plugin.model.AuditAppendResult.failure("boom"));

        var result = moderationService.mute(() -> sessionService.getOrLoadFromDb(7), ModerationActor.of("admin", null), null, Duration.ofMinutes(15)).join();

        assertThat(result.isSuccess()).isTrue();
        verify(network).post(argThat(event -> event instanceof ModerationMuteCreatedV1));
        verify(network, never()).post(argThat(event -> event instanceof ModerationAuditAppendedV1));
    }

    @Test
    @DisplayName("unmute deletes mute when player exists")
    void unmuteByIdSuccess() {
        var target = PlayerData.builder()
                .uuid("uuid-4")
                .nickname("Target2")
                .build();
        when(sessionService.getOrLoadFromDb(8)).thenReturn(target);
        when(muteDataRepository.delete("uuid-4")).thenReturn(true);

        var result = moderationService.unmute(() -> sessionService.getOrLoadFromDb(8), ModerationActor.of("admin", "123")).join();

        assertThat(result.isSuccess()).isTrue();
        verify(network).post(argThat(event ->
                event instanceof ModerationAuditAppendedV1 auditEvent
                        && ModerationMessages.ModerationAuditAppendedV1.MESSAGE_TYPE.equals(ModerationAuditAppendedV1.MESSAGE_TYPE)));
        verify(network).post(argThat(event ->
                event instanceof ModerationPardonCommandV1 pardon
                        && ModerationMessages.ModerationPardonCommandV1.MESSAGE_TYPE.equals(ModerationPardonCommandV1.MESSAGE_TYPE)
                        && "uuid-4".equals(pardon.target().playerUuid())
                        && "Target2".equals(pardon.target().playerName())));
        verify(muteDataRepository).delete("uuid-4");
    }

    @Test
    @DisplayName("unmute still succeeds when audit append fails after delete")
    void unmuteByIdAuditFailureDoesNotFlipResultToFailure() {
        var target = PlayerData.builder().uuid("uuid-4").nickname("Target2").build();
        when(sessionService.getOrLoadFromDb(8)).thenReturn(target);
        when(muteDataRepository.delete("uuid-4")).thenReturn(true);
        when(auditService.append(any())).thenReturn(org.xcore.plugin.model.AuditAppendResult.failure("boom"));

        var result = moderationService.unmute(() -> sessionService.getOrLoadFromDb(8), ModerationActor.of("admin", "123")).join();

        assertThat(result.isSuccess()).isTrue();
        verify(network, never()).post(argThat(event -> event instanceof ModerationAuditAppendedV1));
        verify(network).post(argThat(event -> event instanceof ModerationPardonCommandV1));
    }

    @Test
    @DisplayName("unmute fails when mute delete does not remove anything")
    void unmuteByIdFailsWhenDeleteFails() {
        var target = PlayerData.builder()
                .uuid("uuid-4")
                .nickname("Target2")
                .build();
        when(sessionService.getOrLoadFromDb(8)).thenReturn(target);
        when(muteDataRepository.delete("uuid-4")).thenReturn(false);

        var result = moderationService.unmute(() -> sessionService.getOrLoadFromDb(8), ModerationActor.of("admin", "123")).join();

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessage()).contains("Failed to delete mute");
    }

    @Test
    @DisplayName("ban saves before side effects")
    void banByIdSavesBeforeSideEffects() {
        var target = PlayerData.builder()
                .pid(9)
                .uuid("uuid-9")
                .nickname("Target9")
                .build();
        when(playerDataRepository.findByPid(9)).thenReturn(target);
        when(banDataRepository.save(any())).thenReturn(true);

        var result = moderationService.ban(() -> playerDataRepository.findByPid(9), ModerationActor.of("admin", "999"), null, Duration.ofMinutes(10), true).join();

        assertThat(result.isSuccess()).isTrue();
        var order = inOrder(banDataRepository, network);
        order.verify(banDataRepository).save(any(BanData.class));
        verify(auditService).append(any());
        order.verify(network).post(argThat(event ->
                event instanceof ModerationBanCreatedV1 canonical
                        && ModerationMessages.ModerationBanCreatedV1.MESSAGE_VERSION == ModerationBanCreatedV1.MESSAGE_VERSION
                        && canonical.target() != null
                        && "uuid-9".equals(canonical.target().playerUuid())
                        && "Target9".equals(canonical.target().playerName())
                        && canonical.actor() != null
                        && "999".equals(canonical.actor().actorDiscordId())
                        && "test-server".equals(canonical.server())));
        order.verify(network).post(argThat(event ->
                event instanceof ModerationAuditAppendedV1 auditEvent
                        && ModerationMessages.ModerationAuditAppendedV1.MESSAGE_TYPE.equals(ModerationAuditAppendedV1.MESSAGE_TYPE)));
        order.verify(network).post(argThat(event ->
                event instanceof ModerationKickBannedCommandV1 kick
                        && ModerationMessages.ModerationKickBannedCommandV1.MESSAGE_TYPE.equals(ModerationKickBannedCommandV1.MESSAGE_TYPE)
                        && "uuid-9".equals(kick.target().playerUuid())
                        && "Target9".equals(kick.target().playerName())
                        && "test-server".equals(kick.server())));
    }

    @Test
    @DisplayName("ban fails when ban persistence fails")
    void banByIdFailsWhenSaveFails() {
        var target = PlayerData.builder()
                .pid(9)
                .uuid("uuid-9")
                .nickname("Target9")
                .build();
        when(playerDataRepository.findByPid(9)).thenReturn(target);
        when(banDataRepository.save(any())).thenReturn(false);

        var result = moderationService.ban(() -> playerDataRepository.findByPid(9), ModerationActor.of("admin", null), null, Duration.ofMinutes(10), true).join();

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessage()).contains("Failed to save ban");
        verifyNoInteractions(network, auditService);
    }

    @Test
    @DisplayName("ban still succeeds when audit append fails after ban persistence")
    void banByIdAuditFailureDoesNotFlipResultToFailure() {
        var target = PlayerData.builder().pid(9).uuid("uuid-9").nickname("Target9").build();
        when(playerDataRepository.findByPid(9)).thenReturn(target);
        when(banDataRepository.save(any())).thenReturn(true);
        when(auditService.append(any())).thenReturn(org.xcore.plugin.model.AuditAppendResult.failure("boom"));

        var result = moderationService.ban(() -> playerDataRepository.findByPid(9), ModerationActor.of("admin", null), null, Duration.ofMinutes(10), true).join();

        assertThat(result.isSuccess()).isTrue();
        verify(network).post(argThat(event -> event instanceof ModerationBanCreatedV1));
        verify(network, never()).post(argThat(event -> event instanceof ModerationAuditAppendedV1));
        verify(network).post(argThat(event -> event instanceof ModerationKickBannedCommandV1));
    }

    @Test
    @DisplayName("unban fails when ban delete does not remove anything")
    void unbanByIdFailsWhenDeleteFails() {
        var target = PlayerData.builder()
                .pid(10)
                .uuid("uuid-10")
                .nickname("Target10")
                .build();
        when(playerDataRepository.findByPid(10)).thenReturn(target);
        when(banDataRepository.delete("uuid-10", null)).thenReturn(false);

        var result = moderationService.unban(() -> playerDataRepository.findByPid(10), ModerationActor.of("admin", "123")).join();

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessage()).contains("Failed to delete ban");
    }

    @Test
    @DisplayName("unban still succeeds when audit append fails after delete")
    void unbanByIdAuditFailureDoesNotFlipResultToFailure() {
        var target = PlayerData.builder().pid(10).uuid("uuid-10").nickname("Target10").build();
        when(playerDataRepository.findByPid(10)).thenReturn(target);
        when(banDataRepository.delete("uuid-10", null)).thenReturn(true);
        when(auditService.append(any())).thenReturn(org.xcore.plugin.model.AuditAppendResult.failure("boom"));

        var result = moderationService.unban(() -> playerDataRepository.findByPid(10), ModerationActor.of("admin", "123")).join();

        assertThat(result.isSuccess()).isTrue();
        verify(network, never()).post(argThat(event -> event instanceof ModerationAuditAppendedV1));
        verify(network).post(argThat(event -> event instanceof ModerationPardonCommandV1));
    }

    @Test
    @DisplayName("parsePeriod delegates to TimeService")
    void parsePeriodDelegation() {
        when(time.parsePeriod("90", TimeUnit.MINUTES)).thenReturn(Instant.ofEpochMilli(5_000));

        var result = moderationService.parsePeriod("90", TimeUnit.MINUTES);

        assertThat(result).isEqualTo(Duration.ofMillis(5_000));
        verify(time).parsePeriod("90", TimeUnit.MINUTES);
    }

    @Test
    @DisplayName("parsePeriod returns null when TimeService cannot parse value")
    void parsePeriod_whenTimeServiceReturnsNull_returnsNull() {
        when(time.parsePeriod("bad", TimeUnit.DAYS)).thenReturn(null);

        var result = moderationService.parsePeriod("bad", TimeUnit.DAYS);

        assertThat(result).isNull();
        verify(time).parsePeriod("bad", TimeUnit.DAYS);
    }

    @Test
    void newBanAndRebanHaveDistinctIdsAndPidInStorageAuditAndEvent() {
        var target = PlayerData.builder().pid(567).uuid("target").nickname("Target").build();
        when(playerDataRepository.findByPid(567)).thenReturn(target);
        when(banDataRepository.nextBanId()).thenReturn(1234, 1235);
        when(banDataRepository.save(any())).thenReturn(true);

        var first = moderationService.ban(() -> playerDataRepository.findByPid(567), ModerationActor.of("admin", null), "reason", Duration.ofHours(1), false).join();
        var second = moderationService.ban(() -> playerDataRepository.findByPid(567), ModerationActor.of("admin", null), "reason", Duration.ofHours(1), false).join();

        assertThat(first.getData().orElseThrow().banId).isEqualTo(1234);
        assertThat(second.getData().orElseThrow().banId).isEqualTo(1235);
        assertThat(first.getData().orElseThrow().pid).isEqualTo(567);
        verify(network, never()).post(any(ModerationKickBannedCommandV1.class));
        verify(auditService).append(argThat(command -> command.action() == AuditAction.BAN
                && "1234".equals(command.details().extra.get("ban_id"))));
        verify(network).post(argThat(event -> event instanceof ModerationBanCreatedV1 ban
                && Integer.valueOf(1234).equals(ban.banId())
                && Integer.valueOf(567).equals(ban.target().playerPid())));
    }

    @Test
    void uuidBanResolvesTheKnownPid() {
        when(playerDataRepository.findByUuid("target")).thenReturn(
                PlayerData.builder().uuid("target").pid(-7).build());
        when(banDataRepository.save(any())).thenReturn(true);

        var result = moderationService.banUuidOrIp("target", null, "Target", ModerationActor.of("admin", null), "reason", Duration.ofHours(1)).join();

        assertThat(result.getData().orElseThrow().pid).isEqualTo(-7);
        verify(network).post(argThat(event -> event instanceof ModerationBanCreatedV1 ban
                && Integer.valueOf(-7).equals(ban.target().playerPid())));
    }

    @Test
    void unbanAuditCopiesTheBanIdAndKeepsUuidOnlyDeletion() {
        var target = PlayerData.builder().pid(567).uuid("target").nickname("Target").ip("1.2.3.4").build();
        var ban = BanData.builder().uuid("target").banId(1234).pid(567).build();
        when(banDataRepository.find("target", null)).thenReturn(ban);
        when(banDataRepository.delete("target", null)).thenReturn(true);

        assertThat(moderationService.unban(() -> target, ModerationActor.of("admin", null)).join().isSuccess()).isTrue();

        var order = inOrder(banDataRepository, auditService);
        order.verify(banDataRepository).find("target", null);
        order.verify(banDataRepository).assignBanIdIfMissing(ban);
        order.verify(banDataRepository).delete("target", null);
        order.verify(auditService).append(argThat(command -> command.action() == AuditAction.UNBAN
                && "1234".equals(command.details().extra.get("ban_id"))));
        verify(banDataRepository, never()).delete("target", "1.2.3.4");
    }

    @Test
    void temporaryUnbanHealsLegacyIdentityBeforeAuditingAndKeepsAddressDeletion() {
        var ban = BanData.builder().ip("1.2.3.4").build();
        when(banDataRepository.find(null, "1.2.3.4")).thenReturn(ban);
        org.mockito.Mockito.doAnswer(invocation -> {
            ban.banId = 1234;
            return null;
        }).when(banDataRepository).assignBanIdIfMissing(ban);
        when(banDataRepository.delete(null, "1.2.3.4")).thenReturn(true);

        assertThat(moderationService.unbanUuidOrIp(null, "1.2.3.4", ModerationActor.of("admin", null)).join().isSuccess()).isTrue();

        verify(auditService).append(argThat(command -> command.action() == AuditAction.UNBAN
                && "1234".equals(command.details().extra.get("ban_id"))));
        verify(banDataRepository).delete(null, "1.2.3.4");
    }

    @Test
    void readOnlyBanDoesNotAllocateAnId() {
        when(banDataRepository.isReadOnly()).thenReturn(true);

        var result = moderationService.banUuidOrIp("target", null, "Target", ModerationActor.of("admin", null), "reason", Duration.ofHours(1)).join();

        assertThat(result.isSuccess()).isFalse();
        verify(banDataRepository, never()).nextBanId();
        verifyNoInteractions(auditService, network);
    }

    @Test
    @DisplayName("A ban looks the player up and writes off the game thread, and reads the last IP on it in between")
    void ban_touchesTheGameThreadOnlyForTheLastIp() {
        var storage = new DeferredStorageExecutor();
        List<Runnable> gameThread = new ArrayList<>();
        var service = service(playerDataRepository, banDataRepository, muteDataRepository, network, time, auditService,
                config, new Async(storage.executor(), gameThread::add));
        var target = PlayerData.builder().pid(9).uuid("uuid-9").nickname("Target9").ip("10.0.0.1").build();
        var info = new Administration.PlayerInfo();
        info.lastIP = "10.0.0.9";
        when(admins.getInfoOptional("uuid-9")).thenReturn(info);
        when(playerDataRepository.findByPid(9)).thenReturn(target);
        when(banDataRepository.save(any())).thenReturn(true);

        var result = service.ban(() -> playerDataRepository.findByPid(9), ModerationActor.of("admin", null), null,
                Duration.ofMinutes(10), true);

        verifyNoInteractions(playerDataRepository, banDataRepository, admins);
        storage.runAll();
        verify(playerDataRepository).findByPid(9);
        verifyNoInteractions(banDataRepository, admins);
        assertThat(gameThread).hasSize(1);
        gameThread.removeFirst().run();
        verify(admins).getInfoOptional("uuid-9");
        verifyNoInteractions(banDataRepository);
        storage.runAll();
        assertThat(gameThread).isEmpty();
        assertThat(result.join().getData().orElseThrow().ip).isEqualTo("10.0.0.9");
    }

    @Test
    @DisplayName("A kick is audited off the game thread")
    void recordKick_writesOnTheStorageExecutor() {
        var storage = new DeferredStorageExecutor();
        var service = service(playerDataRepository, banDataRepository, muteDataRepository, network, time, auditService,
                config, new Async(storage.executor(), Runnable::run));

        service.recordKick("uuid-3", 7, "Target", ModerationActor.of("Admin", null));

        verifyNoInteractions(auditService);
        verify(storage.executor()).supply(any());
        storage.runAll();
        verify(auditService).append(any());
    }

    @Test
    void failedLookupCompletesExceptionallyWithoutSideEffects() {
        var storage = new DeferredStorageExecutor();
        var service = service(playerDataRepository, banDataRepository, muteDataRepository, network, time, auditService,
                config, new Async(storage.executor(), Runnable::run));
        var failure = new IllegalStateException("lookup failed");

        var result = service.ban(() -> { throw failure; }, ModerationActor.CONSOLE, null, null, true);
        assertThat(result).isNotDone();
        storage.runAll();

        assertThat(result).hasFailedWithThrowableThat().isSameAs(failure);
        verifyNoInteractions(admins, banDataRepository, auditService, network);
    }

    @Test
    void storageRejectionIsReturnedAndDoesNotInterruptAnAlreadyPerformedKick() {
        var storage = org.mockito.Mockito.mock(org.xcore.plugin.concurrent.StorageExecutor.class);
        var failure = new java.util.concurrent.RejectedExecutionException("at capacity");
        when(storage.supply(any())).thenReturn(java.util.concurrent.CompletableFuture.failedFuture(failure));
        var service = service(playerDataRepository, banDataRepository, muteDataRepository, network, time, auditService,
                config, new Async(storage, Runnable::run));

        var result = service.mute(() -> null, ModerationActor.CONSOLE, null, null);
        service.recordKick("target", 7, "Target", ModerationActor.CONSOLE);

        assertThat(result).hasFailedWithThrowableThat().isSameAs(failure);
        verifyNoInteractions(muteDataRepository, auditService, network);
    }

    @Test
    void muteAndUnmuteUpdateTheCacheOnlyAfterTheirStorageWrite() {
        var storage = new DeferredStorageExecutor();
        var security = new SecurityService(muteDataRepository, () -> sessionService);
        var service = new ModerationService(playerDataRepository, banDataRepository, muteDataRepository, network,
                time, auditService, config, new Async(storage.executor(), Runnable::run), () -> security);
        var target = PlayerData.builder().uuid("target").pid(7).nickname("Target").build();
        var player = org.mockito.Mockito.mock(mindustry.gen.Player.class);
        when(player.uuid()).thenReturn("target");
        when(muteDataRepository.save(any())).thenReturn(true);
        when(muteDataRepository.delete("target")).thenReturn(true);

        var mute = service.mute(() -> target, ModerationActor.CONSOLE, "spam", Duration.ofHours(1));
        verifyNoInteractions(muteDataRepository);
        assertThat(mute).isNotDone();
        storage.runAll();
        assertThat(mute.join().isSuccess()).isTrue();
        assertThat(security.isMuted(player)).isTrue();

        var unmute = service.unmute(() -> target, ModerationActor.CONSOLE);
        assertThat(security.isMuted(player)).isTrue();
        assertThat(unmute).isNotDone();
        storage.runAll();
        assertThat(unmute.join().isSuccess()).isTrue();
        assertThat(security.isMuted(player)).isFalse();
        verify(muteDataRepository, never()).findByUuid(any());
    }

    @Test
    void thrownAuditFailureDoesNotUndoAPersistedSanction() {
        when(banDataRepository.save(any())).thenReturn(true);
        when(auditService.append(any())).thenThrow(new IllegalStateException("audit down"));

        var result = moderationService.banUuidOrIp("target", null, "Target", ModerationActor.CONSOLE, null, null).join();

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getData().orElseThrow().expireDate).isNull();
        verify(network).post(any(ModerationBanCreatedV1.class));
        verify(network).post(any(ModerationKickBannedCommandV1.class));
        verify(network, never()).post(any(ModerationAuditAppendedV1.class));
    }

    @Test
    void concurrentUnmuteWaitsForTheMutesAuditAndCacheEffects() throws Exception {
        var auditStarted = new java.util.concurrent.CountDownLatch(1);
        var finishAudit = new java.util.concurrent.CountDownLatch(1);
        var unmuteStarted = new java.util.concurrent.CountDownLatch(1);
        var sequence = new java.util.concurrent.atomic.AtomicInteger();
        var storage = org.mockito.Mockito.mock(org.xcore.plugin.concurrent.StorageExecutor.class);
        var security = new SecurityService(muteDataRepository, () -> sessionService);
        var service = new ModerationService(playerDataRepository, banDataRepository, muteDataRepository, network,
                time, auditService, config, new Async(storage, Runnable::run), () -> security);
        var target = PlayerData.builder().uuid("target").pid(7).nickname("Target").build();
        when(muteDataRepository.save(any())).thenReturn(true);
        when(muteDataRepository.delete("target")).thenReturn(true);
        when(auditService.append(any())).thenAnswer(call -> {
            if (call.<org.xcore.plugin.model.AuditAppendCommand>getArgument(0).action() == AuditAction.MUTE) {
                auditStarted.countDown();
                assertThat(finishAudit.await(5, TimeUnit.SECONDS)).isTrue();
            }
            return org.xcore.plugin.model.AuditAppendResult.success(validAuditRecord());
        });
        try (var workers = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            when(storage.supply(any())).thenAnswer(call -> {
                java.util.concurrent.Callable<?> task = call.getArgument(0);
                return java.util.concurrent.CompletableFuture.supplyAsync(() -> {
                    if (sequence.incrementAndGet() == 2) unmuteStarted.countDown();
                    try {
                        return task.call();
                    } catch (Exception error) {
                        throw new java.util.concurrent.CompletionException(error);
                    }
                }, workers);
            });
            try {
                var mute = service.mute(() -> target, ModerationActor.CONSOLE, "spam", Duration.ofHours(1));
                assertThat(auditStarted.await(5, TimeUnit.SECONDS)).isTrue();
                var unmute = service.unmute(() -> target, ModerationActor.CONSOLE);
                assertThat(unmuteStarted.await(5, TimeUnit.SECONDS)).isTrue();
                org.assertj.core.api.Assertions.assertThatThrownBy(() -> unmute.get(100, TimeUnit.MILLISECONDS))
                        .isInstanceOf(java.util.concurrent.TimeoutException.class);
                verify(muteDataRepository, never()).delete(any());
                finishAudit.countDown();
                assertThat(mute.get(5, TimeUnit.SECONDS).isSuccess()).isTrue();
                assertThat(unmute.get(5, TimeUnit.SECONDS).isSuccess()).isTrue();
                var player = org.mockito.Mockito.mock(mindustry.gen.Player.class);
                when(player.uuid()).thenReturn("target");
                assertThat(security.isMuted(player)).isFalse();
                verify(muteDataRepository, never()).findByUuid(any());
            } finally {
                finishAudit.countDown();
            }
        }
    }

    private static ModerationService service(PlayerDataRepository players, BanDataRepository bans, MuteDataRepository mutes,
                                             NetworkService network, TimeService time, AuditService audit,
                                             TomlXcoreConfig config, Async async) {
        SecurityService security = org.mockito.Mockito.mock(SecurityService.class);
        return new ModerationService(players, bans, mutes, network, time, audit, config, async, () -> security);
    }

    /** Storage and game thread both run inline, so each action is done when it returns. */
    private static Async inlineAsync() {
        return new Async(InlineStorageExecutor.create(), Runnable::run);
    }

    private static AuditRecord validAuditRecord() {
        return validAuditRecord("audit-target-uuid", "Audit Target", null);
    }

    private static AuditRecord validAuditRecord(String uuid, String nameSnapshot, String ipSnapshot) {
        return AuditRecord.builder()
                .auditId("audit-1")
                .action(AuditAction.NOTE)
                .target(AuditTarget.builder()
                        .uuid(uuid)
                        .nameSnapshot(nameSnapshot)
                        .ipSnapshot(ipSnapshot)
                        .build())
                .actor(AuditActor.builder()
                        .type(AuditActorType.SYSTEM)
                        .nameSnapshot("system")
                        .build())
                .origin(AuditOrigin.builder()
                        .serverId("test-server")
                        .build())
                .occurredAt(Instant.parse("2026-04-27T16:00:00Z"))
                .build();
    }

    private static final class ModerationServiceModule implements AvajeModule {
        @Override
        public Class<?>[] classes() {
            return new Class<?>[]{ModerationService.class};
        }

        @Override
        public void build(Builder builder) {
            if (builder.isBeanAbsent(TomlXcoreConfig.class)) {
                TomlXcoreConfig config = new TomlXcoreConfig();
                config.server.name = "test-server";
                builder.register(config);
            }
            if (builder.isBeanAbsent(ModerationService.class)) {
                builder.register(service(builder.get(PlayerDataRepository.class), builder.get(BanDataRepository.class),
                        builder.get(MuteDataRepository.class), builder.get(NetworkService.class), builder.get(TimeService.class),
                        builder.get(AuditService.class), builder.get(TomlXcoreConfig.class), inlineAsync()));
            }
        }
    }
}
