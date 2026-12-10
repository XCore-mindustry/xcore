package org.xcore.plugin.service;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import mindustry.gen.Groups;
import mindustry.gen.Player;
import mindustry.net.Administration;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.localization.TranslatorLanguagesProvider;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.PlayerPids;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

import static arc.util.Strings.parseInt;
import static mindustry.Vars.netServer;
import static org.xcore.plugin.common.NullSafe.orElse;
import static org.xcore.plugin.common.TextUtils.deepEquals;

@Singleton
public class FindService {

    private final SessionService sessionService;
    private final PlayerDataRepository playerDataRepository;
    private final TranslatorLanguagesProvider translatorLanguages;

    @Inject
    public FindService(SessionService sessionService,
                       PlayerDataRepository playerDataRepository,
                       TranslatorLanguagesProvider translatorLanguages) {
        this.sessionService = sessionService;
        this.playerDataRepository = playerDataRepository;
        this.translatorLanguages = translatorLanguages;
    }

    public Player player(String nameOrId) {
        return orElse(playerById(nameOrId), playerByName(nameOrId));
    }

    public Player playerById(String id) {
        return id.startsWith("#") ? Groups.player.getByID(parseInt(id.substring(1))) : null;
    }

    public Player playerByName(String name) {
        return Groups.player.find(player -> deepEquals(player.name, name));
    }

    public Player playerByUuid(String uuid) {
        if (uuid == null) {
            return null;
        }
        return Groups.player.find(player -> uuid.equals(player.uuid()));
    }

    public PlayerData playerData(String uuidOrPid) {
        if (uuidOrPid == null || uuidOrPid.isBlank()) {
            return null;
        }
        if (uuidOrPid.startsWith("#")) {
            Integer pid = PlayerPids.parse(uuidOrPid);
            return pid == null ? null : getOrLoadFromDb(pid);
        }
        return sessionService.getOrLoadFromDb(uuidOrPid);
    }

    public CompletionStage<PlayerData> playerDataAsync(String uuidOrPid) {
        if (uuidOrPid == null || uuidOrPid.isBlank()) {
            return CompletableFuture.completedFuture(null);
        }
        if (uuidOrPid.startsWith("#")) {
            Integer pid = PlayerPids.parse(uuidOrPid);
            return pid == null ? CompletableFuture.completedFuture(null) : getOrLoadFromDbAsync(pid);
        }
        return sessionService.getOrLoadFromDbAsync(uuidOrPid);
    }

    public Administration.PlayerInfo playerInfo(String name) {
        var player = player(name);
        if (player != null) return player.getInfo();
        return orElse(netServer.admins.getInfoOptional(name), netServer.admins.findByIP(name));
    }

    /**
     * Finds an active online session by player internal ID (pid).
     * Strictly in-memory; returns null if the player is not currently online.
     *
     * @param pid internal player ID
     * @return active Session, or null if not online
     */
    public Session findOnlineByPid(int pid) {
        if (!PlayerPids.isAssigned(pid)) return null;
        for (var session : sessionService.getAllCachedSnapshot()) {
            if (session.data != null && session.data.pid == pid) {
                return session;
            }
        }
        return null;
    }

    /**
     * Gets cached player data by internal player ID.
     * <p>
     * Note: This performs a linear search through the cache.
     * Use sparingly for performance reasons.
     *
     * @param pid internal player ID
     * @return PlayerData from cache or database, or null if not found
     */
    public PlayerData getOrLoadFromDb(int pid) {
        if (!PlayerPids.isAssigned(pid)) return null;
        Session online = findOnlineByPid(pid);
        if (online != null && online.data != null) {
            return online.data;
        }

        return playerDataRepository.findByPid(pid);
    }

    /**
     * Asynchronously gets player data by internal player ID with in-memory cache check.
     */
    public CompletionStage<PlayerData> getOrLoadFromDbAsync(int pid) {
        if (!PlayerPids.isAssigned(pid)) {
            return CompletableFuture.completedFuture(null);
        }
        Session online = findOnlineByPid(pid);
        if (online != null && online.data != null) {
            return CompletableFuture.completedFuture(online.data);
        }
        return playerDataRepository.findByPidAsync(pid);
    }

    /**
     * Знаходить онлайн-сесію за юзернеймом у кеші пам'яті.
     */
    public Session findOnlineByUsername(String username) {
        if (username == null || username.isBlank()) return null;
        for (var session : sessionService.getAllCachedSnapshot()) {
            if (session.data != null && username.equalsIgnoreCase(session.data.username)) {
                return session;
            }
        }
        return null;
    }

    /**
     * Універсальний пошук гравця за будь-яким ідентифікатором:
     * #12 / 12 (PID), @username / username, UUID.
     * Спочатку перевіряє швидкий кеш онлайну, потім звертається до MongoDB.
     */
    public PlayerData resolvePlayerData(String target) {
        if (target == null || target.isBlank()) {
            return null;
        }
        target = target.trim();

        if (target.startsWith("@") && target.length() > 1) {
            String name = target.substring(1);
            Session online = findOnlineByUsername(name);
            if (online != null && online.data != null) return online.data;
            return playerDataRepository.findByUsername(name);
        }

        Integer pid = PlayerPids.parse(target);
        if (pid != null) {
            PlayerData data = getOrLoadFromDb(pid);
            if (data != null) return data;
        }

        Session online = findOnlineByUsername(target);
        if (online != null && online.data != null) return online.data;
        PlayerData byUser = playerDataRepository.findByUsername(target);
        if (byUser != null) return byUser;

        return sessionService.getOrLoadFromDb(target);
    }

    /** Looks up the in-memory session cache on the calling game thread before starting storage I/O. */
    public CompletionStage<PlayerData> resolvePlayerDataAsync(String target) {
        if (target == null || target.isBlank()) {
            return CompletableFuture.completedFuture(null);
        }
        String cleanTarget = target.trim();
        boolean usernameOnly = cleanTarget.startsWith("@") && cleanTarget.length() > 1;
        String username = usernameOnly ? cleanTarget.substring(1) : cleanTarget;
        Session online = findOnlineByUsername(username);
        PlayerData cachedByUsername = online != null ? online.data : null;

        if (usernameOnly) {
            return cachedByUsername != null ? CompletableFuture.completedFuture(cachedByUsername)
                    : playerDataRepository.findByUsernameAsync(username);
        }

        Session exact = sessionService.get(cleanTarget);
        PlayerData cachedByUuid = exact != null ? exact.data : null;
        Integer pid = PlayerPids.parse(cleanTarget);
        var byPid = pid != null ? getOrLoadFromDbAsync(pid) : CompletableFuture.<PlayerData>completedFuture(null);
        return byPid.thenCompose(data -> {
            if (data != null || cachedByUsername != null) {
                return CompletableFuture.completedFuture(data != null ? data : cachedByUsername);
            }
            return playerDataRepository.findByUsernameAsync(username).thenCompose(named -> {
                if (named != null || cachedByUuid != null) {
                    return CompletableFuture.completedFuture(named != null ? named : cachedByUuid);
                }
                return playerDataRepository.findByUuidAsync(cleanTarget);
            });
        });
    }

    public String findTranslatorLanguage(String locale) {
        return translatorLanguages.getLanguages().orderedKeys().find(locale::startsWith);
    }
}