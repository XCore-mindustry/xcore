package org.xcore.plugin.command.controller.server;

import arc.util.Log;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.incendo.cloud.annotations.Argument;
import org.incendo.cloud.annotations.Command;
import org.xcore.plugin.cloud.XCoreSender;
import org.xcore.plugin.command.controller.CloudServerController;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.player.Badge;
import org.xcore.plugin.service.FindService;
import org.xcore.plugin.service.NetworkService;
import org.xcore.plugin.service.PlayerDisplayService;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.protocol.generated.messages.identity.IdentityMessages.PlayerBadgeInventoryChangedCommandV1;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.stream.Collectors;

@Singleton
public class BadgeAdminController implements CloudServerController {

    private final SessionService sessionService;
    private final FindService find;
    private final NetworkService network;
    private final PlayerDisplayService playerDisplayService;
    private final PlayerDataRepository playerDataRepository;
    private final TomlXcoreConfig config;
    private final Async async;

    @Inject
    public BadgeAdminController(SessionService sessionService,
                                FindService find,
                                NetworkService network,
                                PlayerDisplayService playerDisplayService,
                                PlayerDataRepository playerDataRepository,
                                TomlXcoreConfig config,
                                Async async) {
        this.sessionService = sessionService;
        this.find = find;
        this.network = network;
        this.playerDisplayService = playerDisplayService;
        this.playerDataRepository = playerDataRepository;
        this.config = config;
        this.async = async;
    }

    @Command("badge grant <player> <id>")
    public void grant(XCoreSender sender,
                      @Argument("player") String player,
                      @Argument("id") String id) {
        changeBadge(sender, player, id, true);
    }

    @Command("badge revoke <player> <id>")
    public void revoke(XCoreSender sender,
                       @Argument("player") String player,
                       @Argument("id") String id) {
        changeBadge(sender, player, id, false);
    }

    @Command("badge list")
    public void list(XCoreSender sender) {
        String badges = Badge.selectableManualBadges().stream()
                .map(badge -> badge.id() + " - " + badge.id())
                .collect(Collectors.joining(", "));

        Log.info("Grantable badges: @", badges);
    }

    private void changeBadge(XCoreSender sender, String playerRef, String badgeId, boolean grant) {
        if (playerRef == null || playerRef.isBlank()) {
            Log.err("Player not found.");
            return;
        }
        String cleanRef = playerRef.trim();
        PlayerData online = findOnline(cleanRef);
        if (online != null) {
            changeBadge(online, badgeId, grant);
            return;
        }
        async.onMain(find.resolvePlayerDataAsync(cleanRef), (target, error) -> {
            if (error != null) {
                Log.err("Player lookup of '" + cleanRef + "' failed", error);
                return;
            }
            changeBadge(target, badgeId, grant);
        });
    }

    private void changeBadge(PlayerData target, String badgeId, boolean grant) {
        if (target == null) {
            Log.err("Player not found.");
            return;
        }

        Badge badge = Badge.byId(badgeId);
        if (badge == null) {
            Log.err("Badge '@' was not found.", badgeId);
            return;
        }

        if (badge.system()) {
            Log.err("Badge '@' cannot be granted or selected manually.", badge.id());
            return;
        }

        boolean owned = target.unlockedBadges != null && target.unlockedBadges.contains(badge.id());
        boolean worn = badge.id().equals(target.activeBadge);
        if (grant && owned) {
            Log.info("Player @ already has badge '@'.", target.nickname, badge.id());
            return;
        }
        if (!grant && !owned && !worn) {
            Log.info("Player @ does not have badge '@'.", target.nickname, badge.id());
            return;
        }

        async.onMain(store(target.uuid, badge.id(), grant, worn), (saved, error) -> {
            if (error != null || !saved) {
                Log.err("Could not save badge '@' of @ (#@). Repeat the command.", badge.id(), target.nickname, target.pid);
                return;
            }
            badgeSaved(target, badge, grant, worn);
        });
    }

    private CompletionStage<Boolean> store(String uuid, String badgeId, boolean grant, boolean worn) {
        if (grant) return playerDataRepository.addUnlockedBadgeAsync(uuid, badgeId);
        // Taken off first: if the second write fails, the badge is still owned and the command can be repeated.
        var takenOff = worn ? playerDataRepository.setActiveBadgeAsync(uuid, "") : CompletableFuture.completedFuture(true);
        return takenOff.thenCompose(done -> done ? playerDataRepository.removeUnlockedBadgeAsync(uuid, badgeId)
                : CompletableFuture.completedFuture(false));
    }

    private void badgeSaved(PlayerData target, Badge badge, boolean grant, boolean worn) {
        Session session = sessionService.get(target.uuid);
        PlayerData data = session != null ? session.data : target;
        Set<String> badges = data.unlockedBadges == null ? new HashSet<>() : new HashSet<>(data.unlockedBadges);
        if (grant) badges.add(badge.id());
        else badges.remove(badge.id());
        data.unlockedBadges = badges;
        if (!grant && worn) data.activeBadge = "";
        if (session != null) playerDisplayService.refresh(session);

        network.post(new PlayerBadgeInventoryChangedCommandV1(
                target.uuid,
                data.activeBadge,
                List.copyOf(badges),
                config.server.name
        ));
        Log.info(grant ? "Granted badge '@' to @ (#@)." : "Revoked badge '@' from @ (#@).",
                badge.id(), target.nickname, target.pid);
    }

    private PlayerData findOnline(String cleanRef) {
        for (Session session : sessionService.getAllCachedSnapshot()) {
            if (session == null || session.data == null) continue;
            if (cleanRef.equalsIgnoreCase(session.data.uuid)
                    || cleanRef.equalsIgnoreCase(session.data.nickname)
                    || cleanRef.equalsIgnoreCase(session.data.customNickname)
                    || (session.data.username != null && !session.data.username.isBlank() &&
                    (cleanRef.equalsIgnoreCase(session.data.username) || cleanRef.equalsIgnoreCase("@" + session.data.username)))) {
                return session.data;
            }
        }

        return null;
    }
}