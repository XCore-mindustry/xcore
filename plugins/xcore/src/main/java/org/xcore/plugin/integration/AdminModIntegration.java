package org.xcore.plugin.integration;

import org.xcore.plugin.permission.Actor;
import org.xcore.plugin.permission.TargetHierarchy;
import org.xcore.plugin.common.PLog;
import arc.struct.ObjectSet;
import com.google.gson.Gson;
import io.avaje.inject.PostConstruct;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.inject.Singleton;
import mindustry.gen.Call;
import org.xcore.protocol.packet.auth.AuthLoginPacket;
import org.xcore.protocol.packet.auth.AuthLogoutPacket;
import org.xcore.protocol.packet.auth.AuthResultPacket;
import org.xcore.protocol.packet.auth.AuthTokenLoginPacket;
import org.xcore.protocol.packet.auth.DiscordLinkInfoPacket;
import org.xcore.protocol.packet.mod.ModFeatures;
import org.xcore.plugin.integration.rollback.PlayerRollbackRegistry;
import org.xcore.plugin.service.AdminAuthService;
import org.xcore.plugin.service.DiscordLinkService;
import org.xcore.plugin.service.ServerRegistryService;
import org.xcore.plugin.service.moderation.BanTerm;
import org.xcore.plugin.service.moderation.ModerationActor;
import org.xcore.plugin.service.moderation.ModerationService;
import org.xcore.plugin.ui.menu.DiscordMenu;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.common.VersionComparator;
import org.xcore.plugin.model.BanRequestData;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.permission.PermissionNodes;
import org.xcore.plugin.permission.PermissionService;
import mindustry.gen.Player;

import java.util.ArrayList;

import static com.ospx.flubundle.Bundle.args;
import static mindustry.Vars.netServer;

@Singleton
public class AdminModIntegration {

    private final PlayerDataRepository playerDataRepository;
    private final SessionService sessionService;
    private final ModerationService moderationService;
    private final AdminAuthService adminAuthService;
    private final DiscordLinkService discordLinkService;
    private final DiscordMenu discordMenu;
    private final Gson rawGson;
    private final Async async;
    private final PermissionService permissions;
    private final TargetHierarchy hierarchy;
    private final ServerRegistryService servers;
    private final PlayerRollbackRegistry rollbacks;
    private final ObjectSet<String> pendingVanillaBanUuids = new ObjectSet<>();

    @Inject
    public AdminModIntegration(PlayerDataRepository playerDataRepository,
                               SessionService sessionService,
                               ModerationService moderationService,
                               AdminAuthService adminAuthService,
                               DiscordLinkService discordLinkService,
                               DiscordMenu discordMenu,
                               @Named("raw") Gson rawGson,
                               Async async,
                               PermissionService permissions,
                               TargetHierarchy hierarchy,
                               ServerRegistryService servers,
                               PlayerRollbackRegistry rollbacks) {
        this.playerDataRepository = playerDataRepository;
        this.sessionService = sessionService;
        this.moderationService = moderationService;
        this.adminAuthService = adminAuthService;
        this.discordLinkService = discordLinkService;
        this.discordMenu = discordMenu;
        this.rawGson = rawGson;
        this.async = async;
        this.permissions = permissions;
        this.hierarchy = hierarchy;
        this.servers = servers;
        this.rollbacks = rollbacks;
    }

    /** What this server announces in {@link ModFeatures#SERVER}. */
    String serverFeatures() {
        var features = new ArrayList<String>();
        if (rollbacks.available()) features.add(ModFeatures.BAN_ROLLBACK);
        return ModFeatures.encode(features);
    }

    @PostConstruct
    public void init() {
        netServer.addPacketHandler("take_ban_data", (player, content) -> {
            if (!permissions.has(player, PermissionNodes.MODERATION_BAN)) return;
            var session = sessionService.get(player);
            if (session == null) return;

            BanRequestData req;
            try {
                req = rawGson.fromJson(content, BanRequestData.class);
            } catch (Exception e) {
                PLog.err("Failed to process ban request from '@': @", player.name, e.getMessage());
                session.locale().send("error-processing-request", args());
                return;
            }

            if (req == null) {
                session.locale().send("error-processing-request", args());
                return;
            }
            long world = rollbacks.world();

            async.onMain(playerDataRepository.findByPidAsync(req.pid), (targetData, lookupError) -> {
                if (sessionService.get(player) != session) return;
                if (lookupError != null) {
                    PLog.err("Ban lookup of pid " + req.pid + " failed", lookupError);
                    session.locale().send("error-processing-request", args());
                    Call.clientPacketReliable(player.con, "give_ban_data", content);
                    return;
                }
                if (targetData == null) {
                    session.locale().send("error-player-not-found", args());
                    Call.clientPacketReliable(player.con, "give_ban_data", content);
                    return;
                }

                hierarchy.whenAllowed(session, targetData.uuid, PermissionNodes.MODERATION_BAN, () -> {
                    var term = moderationService.parseBanTerm(req.duration);

                    if (term == null) {
                        session.locale().send(BanTerm.ERROR_KEY, BanTerm.errorArgs());
                        Call.clientPacketReliable(player.con, "give_ban_data", content);
                        return;
                    }

                    var actor = ModerationActor.of(new Actor.PlayerActor(player.uuid(), session));
                    async.onMain(moderationService.ban(() -> targetData, actor, req.reason, term.duration(), true), (result, error) -> {
                        if (error != null || !result.isSuccess() || result.getData().isEmpty()) {
                            if (error != null) PLog.err("Ban of " + targetData.uuid + " failed", error);
                            session.locale().send("error-processing-request", args());
                            Call.clientPacketReliable(player.con, "give_ban_data", content);
                            return;
                        }

                        clearPendingVanillaBan(targetData.uuid);
                        // After the ban, so a refused ban never rolls anyone back, and only on the map it was asked for.
                        if (req.rollback && rollbacks.world() != world) {
                            session.locale().send("ban-rollback-map-changed", args("nickname", targetData.nickname));
                        } else if (req.rollback) {
                            rollbacks.rollback(player, targetData.uuid, targetData.nickname, targetData.pid);
                        }
                        sessionService.broadcast("tempban-player-banned", args(
                                "adminName", player.coloredName(),
                                "playerName", req.name != null ? req.name : targetData.nickname
                        ));
                        PLog.info("@ banned @ (@) for @", player.plainName(), targetData.nickname, targetData.uuid, req.duration);
                        session.locale().send("commands-ban-success", args("nickname", targetData.nickname));
                    });
                }, () -> {
                    session.locale().send(TargetHierarchy.DENIED_KEY, args());
                    Call.clientPacketReliable(player.con, "give_ban_data", content);
                });
            });
        });

        netServer.addPacketHandler("cancel_ban_data", (player, content) -> {
            if (!permissions.has(player, PermissionNodes.MODERATION_BAN)) return;
            var session = sessionService.get(player);
            BanRequestData req;
            try {
                req = rawGson.fromJson(content, BanRequestData.class);
            } catch (Exception e) {
                PLog.err("Failed to process ban cancellation from '@': @", player.name, e.getMessage());
                if (session != null) {
                    session.locale().send("error-processing-request", args());
                }
                return;
            }

            if (req == null) {
                return;
            }

            async.onMain(playerDataRepository.findByPidAsync(req.pid), (targetData, error) -> {
                if (error != null) {
                    PLog.err("Ban cancellation lookup of pid " + req.pid + " failed", error);
                    return;
                }
                if (targetData == null) return;
                clearPendingVanillaBan(targetData.uuid);
                if (session != null && sessionService.get(player) == session) {
                    session.locale().send("ban-cancelled", args("nickname", targetData.nickname));
                }
            });
        });

        netServer.addPacketHandler("adm_mod_end", (player, content) -> {
            var session = sessionService.get(player);
            if (session == null) return;
            var data = session.data;

            if (data == null || data.adminModVersion != null) return;
            PLog.info("Player @ joined with the Admin mod version '@'", player.plainName(), content);

            var requiredVersion = "1.3";
            if (VersionComparator.compareVersions(content, "1.3") < 0) {
                String kickMsg = session.locale().format("kick-admintools-outdated", args(
                        "version", content,
                        "requiredVersion", requiredVersion));
                player.con.kick(kickMsg, 0);
                return;
            }
            data.adminModVersion = content;
            Call.clientPacketReliable(player.con, ModFeatures.SERVER, serverFeatures());
            Call.clientPacketReliable(player.con, "adm_servers", serverList(servers.snapshot()));

            // Push updated auth & discord link status to AdminTools client
            adminAuthService.pushStatus(player);
        });

        // Once per connection, right after adm_mod_end. Releases before the handshake never send it.
        netServer.addPacketHandler(ModFeatures.CLIENT, (player, content) -> {
            var session = sessionService.get(player);
            if (session == null || session.data == null || session.data.adminModVersion == null
                    || !session.data.adminModFeatures.isEmpty()) return;
            session.data.adminModFeatures = ModFeatures.decode(content);
        });

        netServer.addPacketHandler("adm_auth_status_req", (player, content) -> {
            adminAuthService.pushStatus(player);
        });

        netServer.addPacketHandler("adm_discord_link_req", (player, content) -> {
            if (player == null) return;
            var session = sessionService.get(player);
            if (session == null || session.data == null || player.con == null) return;
            boolean hasMod = session.data.adminModVersion != null;
            discordLinkService.requestCode(session, false, res -> {
                if (player.con == null) return;
                var packet = res.success()
                        ? new DiscordLinkInfoPacket(true, res.code(), res.expiresAt(), null)
                        : new DiscordLinkInfoPacket(false, "", 0L, res.errorKey());
                Call.clientPacketReliable(player.con, "adm_discord_link_info", rawGson.toJson(packet));
                // Only show intrusive server dialog for vanilla/mobile players without the modern mod UI.
                // Opened after the first request finishes so both reuse one pending code.
                if (!hasMod) {
                    discordMenu.linking(player.uuid(), false);
                } else if (!res.success()) {
                    // The mod shows one text for every failure, so the reason goes to the chat.
                    session.locale().send(res.errorMessageKey(), DiscordLinkService.MESSAGE_ARGS);
                }
            });
        });

        netServer.addPacketHandler("adm_auth_login", (player, content) -> {
            if (player == null || player.con == null) return;
            AuthLoginPacket req;
            try {
                req = rawGson.fromJson(content, AuthLoginPacket.class);
            } catch (Exception e) {
                PLog.err("Failed to process auth request from '@': @", player.name, e.getMessage());
                if (player.con != null) {
                    var resp = new AuthResultPacket(-1, "SESSION_NOT_FOUND", "error-processing-request");
                    Call.clientPacketReliable(player.con, "adm_auth_result", rawGson.toJson(resp));
                }
                return;
            }

            if (req == null) {
                if (player.con != null) {
                    var resp = new AuthResultPacket(-1, "SESSION_NOT_FOUND", "error-processing-request");
                    Call.clientPacketReliable(player.con, "adm_auth_result", rawGson.toJson(resp));
                }
                return;
            }

            int requestId = req.requestId;
            String password = req.password;
            boolean rememberDevice = req.rememberDevice;
            try {
                var rejected = adminAuthService.rejectLogin(player, password);
                if (rejected != null) {
                    replyToLogin(player, requestId, rejected);
                    return;
                }

                // BCrypt takes long enough to stall the tick, so it runs on a storage thread
                // against a copy holding only what it needs, and the outcome is applied to
                // the live session back here.
                var live = sessionService.get(player.uuid()).data;
                var credentials = PlayerData.builder()
                        .uuid(live.uuid)
                        .password(live.password)
                        .build();
                async.forPlayer(player,
                        () -> adminAuthService.checkPassword(credentials, password),
                        (online, verification) -> {
                            var result = adminAuthService.applyLogin(online, credentials, verification, rememberDevice);
                            if (result.isSuccess() && (verification.created() || result.token() != null)) {
                                persist(online);
                            }
                            replyToLogin(online, requestId, result);
                        },
                        (online, error) -> replyToFailedLogin(online, requestId, error));
            } catch (Exception e) {
                replyToFailedLogin(player, requestId, e);
            }
        });

        netServer.addPacketHandler("adm_auth_token_login", (player, content) -> {
            if (player == null || player.con == null) return;
            AuthTokenLoginPacket req;
            try {
                req = rawGson.fromJson(content, AuthTokenLoginPacket.class);
            } catch (Exception e) {
                PLog.err("Failed to process token auth request from '@': @", player.name, e.getMessage());
                if (player.con != null) {
                    var resp = new AuthResultPacket(-1, "TOKEN_INVALID", "error-token-invalid");
                    Call.clientPacketReliable(player.con, "adm_auth_result", rawGson.toJson(resp));
                }
                return;
            }

            if (req == null) {
                if (player.con != null) {
                    var resp = new AuthResultPacket(-1, "TOKEN_INVALID", "error-token-invalid");
                    Call.clientPacketReliable(player.con, "adm_auth_result", rawGson.toJson(resp));
                }
                return;
            }

            try {
                var result = adminAuthService.resumeWithToken(player, req.token);
                if (result.isSuccess()) {
                    persist(player);
                }
                if (player.con != null) {
                    var resp = new AuthResultPacket(req.requestId, result.status().name(), result.messageKey(), result.token());
                    Call.clientPacketReliable(player.con, "adm_auth_result", rawGson.toJson(resp));

                    adminAuthService.pushStatus(player);
                }
            } catch (Exception e) {
                PLog.err("Error during token authentication for '@': @", player.name, e.getMessage());
                if (player.con != null) {
                    var resp = new AuthResultPacket(req.requestId, "TOKEN_INVALID", "error-token-invalid");
                    Call.clientPacketReliable(player.con, "adm_auth_result", rawGson.toJson(resp));
                }
            }
        });

        netServer.addPacketHandler("adm_auth_logout", (player, content) -> {
            if (player == null) return;
            AuthLogoutPacket req = null;
            if (content != null && !content.isBlank()) {
                try {
                    req = rawGson.fromJson(content, AuthLogoutPacket.class);
                } catch (Exception ignored) {}
            }
            adminAuthService.logout(player, req != null ? req.token : null);
        });
    }

    /** The portal's servers as {@code host:port}; this server has an empty host, as the client knows its address. */
    static String serverList(java.util.List<ServerRegistryService.ServerStatus> statuses) {
        var list = new java.util.ArrayList<String>();
        for (var status : statuses) {
            list.add((status.isCurrent() ? "" : status.host()) + ":" + status.template().port());
        }
        return String.join(",", list);
    }

    private void replyToLogin(Player player, int requestId, AdminAuthService.AuthResult result) {
        if (player.con == null) {
            return;
        }
        var resp = new AuthResultPacket(requestId, result.status().name(), result.messageKey(), result.token());
        Call.clientPacketReliable(player.con, "adm_auth_result", rawGson.toJson(resp));

        adminAuthService.pushStatus(player);
    }

    private void replyToFailedLogin(Player player, int requestId, Throwable error) {
        PLog.err("Error during authentication for '@': @", player.name, error.getMessage());
        if (player.con != null) {
            var resp = new AuthResultPacket(requestId, "SESSION_NOT_FOUND", "error-processing-request");
            Call.clientPacketReliable(player.con, "adm_auth_result", rawGson.toJson(resp));
        }
    }

    /** Stores the player's data off the game thread after a login changed their credentials. */
    private void persist(Player player) {
        var session = sessionService.get(player.uuid());
        if (session != null && session.data != null) {
            var data = session.data;
            async.run(() -> sessionService.persistData(data));
        }
    }

    public void holdVanillaBan(String uuid) {
        if (uuid == null) {
            return;
        }

        netServer.admins.banPlayerID(uuid);
        pendingVanillaBanUuids.add(uuid);
    }

    private void clearPendingVanillaBan(String uuid) {
        if (uuid == null || !pendingVanillaBanUuids.remove(uuid)) {
            return;
        }

        netServer.admins.unbanPlayerID(uuid);
    }
}
