package org.xcore.plugin.service;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.bson.types.ObjectId;
import org.xcore.plugin.model.PlayerPids;
import org.xcore.protocol.generated.messages.chat.ChatMessages.ChatPrivateV1;
import org.xcore.plugin.common.Pagination;
import org.xcore.plugin.common.PLog;
import org.xcore.plugin.concurrent.Async;
import org.xcore.plugin.config.TomlSecretsConfig;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.database.repository.PlayerDataRepository;
import org.xcore.plugin.database.repository.PrivateMessageRepository;
import org.xcore.plugin.model.PlayerData;
import org.xcore.plugin.model.PrivateMessage;
import org.xcore.plugin.session.Session;
import org.xcore.plugin.session.SessionService;
import org.xcore.plugin.social.friends.FriendService;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.Predicate;
import java.util.function.Supplier;

import static com.ospx.flubundle.Bundle.args;

@Singleton
public class PrivateMessageService {

    private final PrivateMessageRepository privateMessageRepository;
    private final SessionService sessionService;
    private final FindService find;
    private final PlayerDataRepository playerDataRepository;
    private final SecurityService securityService;
    private final NetworkService networkService;
    private final TomlXcoreConfig config;
    private final TomlSecretsConfig secretsConfig;
    private final Async async;
    private final FriendService friends;

    @Inject
    public PrivateMessageService(PrivateMessageRepository privateMessageRepository,
                                 SessionService sessionService,
                                 FindService find,
                                 PlayerDataRepository playerDataRepository,
                                 SecurityService securityService,
                                 NetworkService networkService,
                                 TomlXcoreConfig config,
                                 TomlSecretsConfig secretsConfig,
                                 Async async,
                                 FriendService friends) {
        this.privateMessageRepository = privateMessageRepository;
        this.sessionService = sessionService;
        this.find = find;
        this.playerDataRepository = playerDataRepository;
        this.securityService = securityService;
        this.networkService = networkService;
        this.config = config;
        this.secretsConfig = secretsConfig;
        this.async = async;
        this.friends = friends;
    }

    /** Sends a message to a player by pid. The future completes on the game thread. */
    public CompletableFuture<Boolean> send(Session senderSession, int targetPid, String rawMessage) {
        return sendTo(senderSession, () -> find.getOrLoadFromDbAsync(targetPid), rawMessage, "error-player-not-found");
    }

    /** Sends a message to a player named by #pid, @username, username or uuid. */
    public CompletableFuture<Boolean> sendByTarget(Session senderSession, String target, String rawMessage) {
        return sendTo(senderSession, () -> find.resolvePlayerDataAsync(target), rawMessage, "error-player-not-found");
    }

    /** Answers the last player the sender wrote to or heard from. */
    public CompletableFuture<Boolean> reply(Session senderSession, String message) {
        return sendTo(senderSession, () -> lastCorrespondent(senderSession), message, "error-private-message-no-reply-target");
    }

    private CompletableFuture<Boolean> sendTo(Session senderSession, Supplier<CompletionStage<PlayerData>> lookup,
                                              String rawMessage, String notFoundKey) {
        if (!hasActiveSender(senderSession)) {
            return CompletableFuture.completedFuture(false);
        }

        if (securityService.checkAndNotifyMuted(senderSession.player)) {
            return CompletableFuture.completedFuture(false);
        }

        // The lookup reads the session cache here, on the game thread; storage answers off it.
        return lookup.get().toCompletableFuture()
                .thenComposeAsync(data -> deliver(senderSession, usable(data), rawMessage, notFoundKey), async::main)
                .exceptionallyAsync(error -> failed(senderSession, error), async::main);
    }

    /** Back on the game thread with the target: the checks, in the order players know them. */
    private CompletionStage<Boolean> deliver(Session senderSession, PlayerData targetData,
                                             String rawMessage, String notFoundKey) {
        if (!isLive(senderSession)) {
            return CompletableFuture.completedFuture(false);
        }

        if (targetData == null) {
            senderSession.locale().send(notFoundKey, args());
            return CompletableFuture.completedFuture(false);
        }

        if (Objects.equals(targetData.uuid, senderSession.data.uuid)) {
            senderSession.locale().send("error-private-message-self", args());
            return CompletableFuture.completedFuture(false);
        }

        String message = normalizeMessage(rawMessage);
        if (message == null) {
            senderSession.locale().send("error-private-message-empty", args());
            return CompletableFuture.completedFuture(false);
        }

        if (message.length() > secretsConfig.messages.privateMessages.maxLength) {
            senderSession.locale().send("error-private-message-too-long", args("max", secretsConfig.messages.privateMessages.maxLength));
            return CompletableFuture.completedFuture(false);
        }

        if (isRateLimited(senderSession)) {
            long remaining = cooldownRemainingSeconds(senderSession);
            senderSession.locale().send("error-private-message-cooldown", args("seconds", remaining));
            return CompletableFuture.completedFuture(false);
        }

        if (targetData.blockedPrivateUuids != null && targetData.blockedPrivateUuids.contains(senderSession.data.uuid)) {
            senderSession.locale().send("error-private-message-target-unavailable", args());
            return CompletableFuture.completedFuture(false);
        }

        // Taken now, so a second message sent while this one is checked and saved meets the cooldown.
        long previousMessageAt = senderSession.lastPrivateMessageAt;
        senderSession.lastPrivateMessageAt = System.currentTimeMillis();
        return privateMessageRepository.countUnreadAsync(targetData.uuid).toCompletableFuture()
                .thenComposeAsync(unread -> save(senderSession, targetData, message, unread), async::main)
                .whenCompleteAsync((sent, error) -> {
                    if (!Boolean.TRUE.equals(sent)) senderSession.lastPrivateMessageAt = previousMessageAt;
                }, async::main);
    }

    private CompletionStage<Boolean> save(Session senderSession, PlayerData targetData, String message, long unread) {
        if (!isLive(senderSession)) {
            return CompletableFuture.completedFuture(false);
        }

        if (unread >= secretsConfig.messages.privateMessages.unreadLimit) {
            senderSession.locale().send("error-private-message-target-unavailable", args());
            return CompletableFuture.completedFuture(false);
        }

        PrivateMessage privateMessage = new PrivateMessage();
        privateMessage.fromUuid = senderSession.data.uuid;
        privateMessage.fromPid = senderSession.data.pid;
        privateMessage.fromName = senderSession.player.coloredName();
        privateMessage.toUuid = targetData.uuid;
        privateMessage.toPid = targetData.pid;
        privateMessage.message = message;

        return privateMessageRepository.saveAsync(privateMessage).handleAsync((saved, error) -> {
            if (error != null || !Boolean.TRUE.equals(saved)) {
                if (error != null) {
                    PLog.err("Private message from " + privateMessage.fromUuid + " was not saved", error);
                }
                if (isLive(senderSession)) {
                    senderSession.locale().send("error-processing-request", args());
                }
                return false;
            }

            deliverOrDispatch(privateMessage, senderSession.data.pid);
            if (isLive(senderSession)) {
                senderSession.lastPrivateTargetPid = targetData.pid;
                senderSession.locale().send("private-message-sent", args(
                        "target", targetData.nickname,
                        "pid", targetData.pid,
                        "message", message
                ));
            }
            return true;
        }, async::main);
    }

    public long countUnread(String uuid) {
        return privateMessageRepository.countUnread(uuid);
    }

    public record InboxPage(int page, int pages, long unread, List<PrivateMessage> messages) {}

    public CompletionStage<InboxPage> inbox(String uuid, int requestedPage) {
        int limit = Math.max(1, secretsConfig.pagination.privateMessagesPerPage);
        return privateMessageRepository.countInboxAsync(uuid).thenCompose(total -> {
            if (total == 0) return CompletableFuture.completedFuture(new InboxPage(1, 1, 0, List.of()));
            var pagination = Pagination.of(total, limit);
            int page = pagination.clampPage(requestedPage);
            return privateMessageRepository.findInboxAsync(uuid, (page - 1) * limit, limit)
                    .thenCombine(privateMessageRepository.countUnreadAsync(uuid),
                            (messages, unread) -> new InboxPage(page, pagination.totalPages(), unread, messages));
        });
    }

    public CompletionStage<PrivateMessage> getMessage(ObjectId id, String recipientUuid) {
        return privateMessageRepository.findByIdAsync(id).thenApply(message ->
                message != null && Objects.equals(message.toUuid, recipientUuid) && !message.recipientDeleted
                        ? message : null);
    }

    public CompletionStage<PrivateMessage> markRead(PrivateMessage message, String recipientUuid) {
        long time = System.currentTimeMillis();
        return privateMessageRepository.markReadAsync(message.id, recipientUuid, time).thenCompose(changed -> {
            // Another client may have read or deleted this message during the lookup.
            if (!changed) return getMessage(message.id, recipientUuid);
            message.readAt = time;
            return CompletableFuture.completedFuture(message);
        });
    }

    public CompletionStage<Boolean> softDelete(ObjectId id, String recipientUuid) {
        return privateMessageRepository.softDeleteAsync(id, recipientUuid);
    }

    public CompletableFuture<Boolean> block(Session session, int targetPid) {
        return onTarget(session, targetPid, targetData -> {
            if (Objects.equals(targetData.uuid, session.data.uuid)) {
                session.locale().send("error-private-message-block-self", args());
                return false;
            }

            if (session.data.blockedPrivateUuids == null) {
                session.data.blockedPrivateUuids = new java.util.HashSet<>();
            }

            if (session.data.blockedPrivateUuids.contains(targetData.uuid)) {
                session.locale().send("private-message-block-already", args("target", targetData.nickname, "pid", targetData.pid));
                return false;
            }

            if (session.data.blockedPrivateUuids.size() >= secretsConfig.messages.privateMessages.blockedLimit) {
                session.locale().send("error-private-message-block-limit", args("limit", secretsConfig.messages.privateMessages.blockedLimit));
                return false;
            }

            session.data.blockedPrivateUuids.add(targetData.uuid);
            playerDataRepository.addBlockedPrivateUuidAsync(session.data.uuid, targetData.uuid);
            // A block ends a friendship and any request between the two.
            friends.forget(session.data, session.player.coloredName(), targetData);
            session.locale().send("private-message-block-success", args("target", targetData.nickname, "pid", targetData.pid));
            return true;
        });
    }

    public CompletableFuture<Boolean> unblock(Session session, int targetPid) {
        return onTarget(session, targetPid, targetData -> {
            if (session.data.blockedPrivateUuids == null || !session.data.blockedPrivateUuids.contains(targetData.uuid)) {
                session.locale().send("private-message-unblock-missing", args("target", targetData.nickname, "pid", targetData.pid));
                return false;
            }

            session.data.blockedPrivateUuids.remove(targetData.uuid);
            playerDataRepository.removeBlockedPrivateUuidAsync(session.data.uuid, targetData.uuid);
            session.locale().send("private-message-unblock-success", args("target", targetData.nickname, "pid", targetData.pid));
            return true;
        });
    }

    /** Looks the pid up, then runs {@code action} on the game thread while the session is still the live one. */
    private CompletableFuture<Boolean> onTarget(Session session, int targetPid, Predicate<PlayerData> action) {
        if (!hasSessionData(session)) {
            return CompletableFuture.completedFuture(false);
        }
        return find.getOrLoadFromDbAsync(targetPid).toCompletableFuture().handleAsync((data, error) -> {
            if (!isLive(session)) {
                return false;
            }
            if (error != null) {
                return failed(session, error);
            }
            PlayerData targetData = usable(data);
            if (targetData == null) {
                session.locale().send("error-player-not-found", args());
                return false;
            }
            return action.test(targetData);
        }, async::main);
    }

    public CompletionStage<List<PlayerData>> listBlocked(Session session) {
        if (session.data.blockedPrivateUuids == null || session.data.blockedPrivateUuids.isEmpty()) {
            return CompletableFuture.completedFuture(List.of());
        }

        var lookups = session.data.blockedPrivateUuids.stream()
                .map(uuid -> sessionService.getOrLoadFromDbAsync(uuid).toCompletableFuture())
                .toList();
        return CompletableFuture.allOf(lookups.toArray(CompletableFuture[]::new))
                .thenApplyAsync(ignored -> lookups.stream()
                        .map(CompletableFuture::resultNow)
                        .filter(Objects::nonNull)
                        .sorted(Comparator.comparingInt(data -> data.pid))
                        .toList(), async::main);
    }

    /** Called on the game thread: the pid written to last, else the other side of the latest conversation. */
    private CompletionStage<PlayerData> lastCorrespondent(Session session) {
        String uuid = session.data.uuid;
        Integer lastPid = session.lastPrivateTargetPid;
        CompletionStage<PlayerData> known = lastPid != null ? find.getOrLoadFromDbAsync(lastPid)
                : CompletableFuture.completedFuture(null);
        return known.thenCompose(data -> data != null ? CompletableFuture.completedFuture(data)
                : async.supply(() -> privateMessageRepository.findLatestConversationMessage(uuid)).future()
                // Back on the game thread for the session cache.
                .thenComposeAsync(latest -> latest == null ? CompletableFuture.completedFuture(null)
                        : sessionService.getOrLoadFromDbAsync(Objects.equals(latest.fromUuid, uuid) ? latest.toUuid : latest.fromUuid),
                        async::main));
    }

    public void deliverIncoming(PrivateMessage message, Session recipientSession) {
        if (recipientSession == null || recipientSession.player == null) {
            return;
        }

        recipientSession.locale().send("private-message-received", args(
                "author", message.fromName,
                "pid", message.fromPid,
                "message", message.message
        ));
    }

    public Integer parseMenuPid(String input) {
        return PlayerPids.parse(input);
    }

    private boolean isRateLimited(Session session) {
        long diff = System.currentTimeMillis() - session.lastPrivateMessageAt;
        return diff < secretsConfig.messages.privateMessages.cooldownSeconds * 1000L;
    }

    private long cooldownRemainingSeconds(Session session) {
        long remainingMillis = secretsConfig.messages.privateMessages.cooldownSeconds * 1000L - (System.currentTimeMillis() - session.lastPrivateMessageAt);
        return Math.max(1L, (long) Math.ceil(remainingMillis / 1000.0));
    }

    private boolean hasActiveSender(Session session) {
        return hasSessionData(session) && session.player != null;
    }

    private boolean hasSessionData(Session session) {
        return session != null && session.data != null;
    }

    private static PlayerData usable(PlayerData targetData) {
        return targetData == null || targetData.uuid == null || targetData.uuid.isBlank() ? null : targetData;
    }

    /** Whether {@code session} is still the one the server holds for its player. */
    private boolean isLive(Session session) {
        return sessionService.get(session.data.uuid) == session;
    }

    private boolean failed(Session session, Throwable error) {
        PLog.err("Private message request of " + session.data.uuid + " failed", error);
        if (isLive(session)) {
            session.locale().send("error-processing-request", args());
        }
        return false;
    }

    private void deliverOrDispatch(PrivateMessage privateMessage, int senderPid) {
        Session recipientSession = sessionService.get(privateMessage.toUuid);
        if (recipientSession != null && recipientSession.player != null) {
            privateMessage.deliveredAt = System.currentTimeMillis();
            privateMessageRepository.saveAsync(privateMessage);
            deliverIncoming(privateMessage, recipientSession);
            recipientSession.lastPrivateTargetPid = senderPid;
            return;
        }

        networkService.post(new ChatPrivateV1(
                privateMessage.fromUuid,
                privateMessage.fromPid,
                privateMessage.fromName,
                privateMessage.toUuid,
                privateMessage.toPid,
                privateMessage.message,
                config.server.name
        ));
    }

    private String normalizeMessage(String rawMessage) {
        if (rawMessage == null) {
            return null;
        }

        String normalized = rawMessage.trim().replace('`', '*');
        return normalized.isBlank() ? null : normalized;
    }
}
