package org.xcore.plugin.service.network;

import arc.func.Cons;
import arc.util.Log;
import com.google.gson.Gson;
import io.lettuce.core.Consumer;
import io.lettuce.core.SetArgs;
import io.lettuce.core.StreamMessage;
import io.lettuce.core.XAutoClaimArgs;
import io.lettuce.core.XReadArgs;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;
import lombok.RequiredArgsConstructor;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.protocol.generated.messages.discord.DiscordMessages.DiscordAccountOperationRequestV1;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages.ModerationAltsRequestV1;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages.ModerationWarnRequestV1;
import org.xcore.protocol.generated.messages.moderation.ModerationMessages.ModerationWarnRevokeRequestV1;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

@RequiredArgsConstructor
final class RedisStreamConsumers {
    /** Requests only the bot may make. The website's credential can append to the streams too, so its are dropped. */
    private static final Set<Class<?>> BOT_ONLY_REQUESTS = Set.of(
            ModerationAltsRequestV1.class, ModerationWarnRequestV1.class, ModerationWarnRevokeRequestV1.class);

    private final TomlXcoreConfig config;
    private final Gson gson;
    private final RedisProtocolRouteAdapter router;
    private final RedisEnvelopeFactory envelopeFactory;
    private final RedisStreamSupport streamSupport;
    private final RedisRpcTracker rpcTracker;
    private final RedisConnectionManager connectionManager;
    private final RedisTransportHealth transportHealth;
    private final List<Thread> subscriberThreads = new CopyOnWriteArrayList<>();
    private final Map<String, Integer> deliveryFailures = new ConcurrentHashMap<>();
    private final AtomicLong consumedEvents = new AtomicLong();
    private final AtomicLong consumeFailures = new AtomicLong();
    private final AtomicLong dlqRouted = new AtomicLong();
    private final AtomicLong reclaimedMessages = new AtomicLong();

    void interruptSubscribers() {
        // One that is registered meanwhile stays in the list, for the next disconnect to interrupt.
        List<Thread> stopping = new ArrayList<>(subscriberThreads);
        stopping.forEach(Thread::interrupt);
        subscriberThreads.removeAll(stopping);
    }

    void reset() {
        transportHealth.setActiveSubscriberThreads(0);
        deliveryFailures.clear();
    }

    <T> RedisSubscriber<T> subscribe(List<String> streams, Class<T> type, Cons<T> listener) {
        RedisSubscriber<T> subscription = new RedisSubscriber<>(this::removeSubscriberThreads);

        for (String stream : streams) {
            Thread thread = Thread.ofVirtual()
                    .name("redis-sub-" + type.getSimpleName() + "-" + stream)
                    .start(() -> keepRunning("consume", stream, () -> consumeLoop(stream, type, listener)));
            registerSubscriberThread(subscription, thread);

            if (config.transport.redis.reclaim.enabled) {
                String group = streamSupport.groupFor(type, stream);
                Thread reclaimThread = Thread.ofVirtual()
                        .name("redis-reclaim-" + type.getSimpleName() + "-" + stream)
                        .start(() -> keepRunning("reclaim", stream, () -> reclaimLoop(stream, group, type, listener)));
                registerSubscriberThread(subscription, reclaimThread);
            }
        }
        return subscription;
    }

    private interface StreamLoop {
        void run() throws InterruptedException;
    }

    /** Starts a loop again when Redis went away before the loop was running, until the subscription ends. */
    private void keepRunning(String loopType, String stream, StreamLoop loop) {
        boolean warned = false;
        while (!Thread.currentThread().isInterrupted()) {
            try {
                loop.run();
            } catch (InterruptedException e) {
                return;
            } catch (Exception e) {
                if (!warned) {
                    warned = true;
                    Log.warn("Redis @ loop stopped for stream @, starting it again: @", loopType, stream, e.getMessage());
                }
                if (!sleepBeforeRetry()) return;
            }
        }
    }

    private <T> void consumeLoop(String stream, Class<T> type, Cons<T> listener) throws InterruptedException {
        try (StatefulRedisConnection<String, String> subConnection = connectionManager.awaitClient().connect()) {
            RedisCommands<String, String> subCommands = subConnection.sync();
            String group = streamSupport.groupFor(type, stream);
            streamSupport.ensureGroup(subCommands, stream, group);
            Consumer<String> consumer = Consumer.from(group, config.transport.redis.consumerName);

            while (!Thread.currentThread().isInterrupted()) {
                List<StreamMessage<String, String>> messages;
                try {
                    messages = subCommands.xreadgroup(
                            consumer,
                            XReadArgs.Builder.block(1000).count(50),
                            XReadArgs.StreamOffset.lastConsumed(stream)
                    );
                } catch (Exception e) {
                    if (streamSupport.isNoGroupError(e)) {
                        streamSupport.ensureGroup(subCommands, stream, group);
                        continue;
                    }
                    if (!sleepWithBackoff("consume", stream, e)) {
                        return;
                    }
                    continue;
                }

                if (messages == null || messages.isEmpty()) {
                    continue;
                }

                if (!deliverBatch(subCommands, stream, group, messages, type, listener, "consume", "dispatch_failed")) {
                    return;
                }
            }
        }
    }

    private <T> void reclaimLoop(String stream, String group, Class<T> type, Cons<T> listener) throws InterruptedException {
        try (StatefulRedisConnection<String, String> reclaimConnection = connectionManager.awaitClient().connect()) {
            RedisCommands<String, String> reclaimCommands = reclaimConnection.sync();
            streamSupport.ensureGroup(reclaimCommands, stream, group);
            String cursor = "0-0";
            Consumer<String> consumer = Consumer.from(group, config.transport.redis.consumerName);

            while (!Thread.currentThread().isInterrupted()) {
                try {
                    var claimed = reclaimCommands.xautoclaim(stream, new XAutoClaimArgs<String>()
                            .consumer(consumer)
                            .minIdleTime(config.transport.redis.reclaim.minIdleMs)
                            .startId(cursor)
                            .count(config.transport.redis.reclaim.batch));

                    if (claimed == null) {
                        Thread.sleep(1000L);
                        continue;
                    }

                    cursor = claimed.getId();
                    List<StreamMessage<String, String>> messages = claimed.getMessages();
                    if (messages == null || messages.isEmpty()) {
                        Thread.sleep(1000L);
                        continue;
                    }

                    reclaimedMessages.addAndGet(messages.size());

                    if (!deliverBatch(reclaimCommands, stream, group, messages, type, listener, "reclaim", "reclaim_dispatch_failed")) {
                        return;
                    }
                } catch (InterruptedException e) {
                    throw e;
                } catch (Exception e) {
                    if (streamSupport.isNoGroupError(e)) {
                        streamSupport.ensureGroup(reclaimCommands, stream, group);
                        continue;
                    }
                    if (!sleepWithBackoff("reclaim", stream, e)) {
                        return;
                    }
                    continue;
                }
            }
        }
    }

    private <T> boolean deliverBatch(RedisCommands<String, String> commands, String stream, String group,
                                     List<StreamMessage<String, String>> messages, Class<T> type,
                                     Cons<T> listener, String loop, String failureReason) {
        for (var message : messages) {
            try {
                if (dispatchStreamMessage(commands, message, type, listener)) {
                    commands.xack(stream, group, message.getId());
                    deliveryFailures.remove(streamSupport.failureKey(stream, message.getId()));
                } else {
                    handleFailedMessage(commands, stream, group, message, failureReason);
                }
            } catch (Exception e) {
                if (!sleepWithBackoff(loop, stream, e)) return false;
            }
        }
        return true;
    }

    private boolean sleepWithBackoff(String loopType, String stream, Exception e) {
        Log.warn("Redis @ loop transient failure on stream @: @", loopType, stream, e.getMessage());
        return sleepBeforeRetry();
    }

    /** Returns false when the thread was interrupted, which ends its subscription. */
    private boolean sleepBeforeRetry() {
        try {
            Thread.sleep(2000L);
            return true;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private <T> boolean dispatchStreamMessage(RedisCommands<String, String> consumerCommands,
                                              StreamMessage<String, String> message,
                                              Class<T> type,
                                              Cons<T> listener) {
        String expiresAtRaw = message.getBody().getOrDefault("expires_at", "0");
        long expiresAt = 0L;
        try {
            expiresAt = Long.parseLong(expiresAtRaw);
            if (expiresAt > 0L && System.currentTimeMillis() > expiresAt) {
                return true;
            }
        } catch (NumberFormatException ignored) {
        }

        // Every request type of a server reads the same stream, so this has to come before the
        // idempotency claim: a subscriber the request is not for would otherwise take the key
        // and the one it is for would drop the request as a duplicate.
        if (router.isRpcRequestType(type)) {
            String expectedRpcType = router.rpcTypeForRequestClass(type);
            String foundRpcType = message.getBody().getOrDefault("rpc_type", "");
            if (expectedRpcType != null && !expectedRpcType.equals(foundRpcType)) {
                return true;
            }
        }

        if (type == DiscordAccountOperationRequestV1.class
                && !RedisNetworkBackend.isAllowedAccountReply(message.getBody().get("requested_by"),
                        message.getBody().get("reply_to"))) return true;
        if (BOT_ONLY_REQUESTS.contains(type)
                && !RedisNetworkBackend.isAllowedBotReply(message.getBody().get("requested_by"),
                        message.getBody().get("reply_to"))) return true;

        String idempotencyRedisKey = null;
        boolean idempotencyClaimed = false;
        if (router.shouldClaimIdempotency(type) && type != DiscordAccountOperationRequestV1.class) {
            String idempotencyKey = message.getBody().getOrDefault("idempotency_key", "");
            if (!idempotencyKey.isBlank()) {
                long ttlSeconds = envelopeFactory.resolveIdempotencyTtlSeconds(expiresAt);
                idempotencyRedisKey = "xcore:idmp:consume:" + config.server.name + ":" + idempotencyKey;
                String claimed = consumerCommands.set(
                        idempotencyRedisKey,
                        "1",
                        SetArgs.Builder.ex(ttlSeconds).nx()
                );
                if (claimed == null) {
                    return true;
                }
                idempotencyClaimed = true;
            }
        }

        String payloadJson = message.getBody().get("payload_json");
        if (payloadJson == null || payloadJson.isBlank()) {
            return true;
        }

        try {
            T event = gson.fromJson(payloadJson, type);
            if (router.isRpcRequestType(type)) {
                String correlationId = message.getBody().getOrDefault("correlation_id", "");
                String replyTo = message.getBody().getOrDefault("reply_to", "xcore:rpc:resp:" + config.server.name);
                String rpcType = message.getBody().getOrDefault("rpc_type", "rpc.unknown");
                rpcTracker.registerInbound(event, correlationId, replyTo, rpcType, System.currentTimeMillis(),
                        message.getBody().getOrDefault("requested_by", ""));
            }
            consumedEvents.incrementAndGet();
            listener.get(event);
            return true;
        } catch (Exception e) {
            if (idempotencyClaimed && idempotencyRedisKey != null) {
                consumerCommands.del(idempotencyRedisKey);
            }
            consumeFailures.incrementAndGet();
            Log.warn("Redis consume decode/dispatch failed for stream message @: @", message.getId(), e.getMessage());
            return false;
        }
    }

    private <T> void registerSubscriberThread(RedisSubscriber<T> subscription, Thread thread) {
        subscriberThreads.add(thread);
        subscription.attach(thread);
        transportHealth.setActiveSubscriberThreads(subscriberThreads.size());
    }

    private void removeSubscriberThreads(List<Thread> threads) {
        subscriberThreads.removeAll(threads);
        transportHealth.setActiveSubscriberThreads(subscriberThreads.size());
    }

    private void handleFailedMessage(RedisCommands<String, String> commands,
                                     String stream,
                                     String group,
                                     StreamMessage<String, String> message,
                                     String reason) {
        String key = streamSupport.failureKey(stream, message.getId());
        int attempt = deliveryFailures.merge(key, 1, Integer::sum);
        int maxAttempts = Math.max(1, config.transport.redis.dlq.maxDeliveryAttempts);

        if (attempt >= maxAttempts) {
            if (config.transport.redis.dlq.enabled) {
                routeToDlq(commands, stream, group, message, attempt, reason);
            }
            commands.xack(stream, group, message.getId());
            deliveryFailures.remove(key);
        }
    }

    private void routeToDlq(RedisCommands<String, String> commands,
                            String sourceStream,
                            String sourceGroup,
                            StreamMessage<String, String> message,
                            int attempts,
                            String reason) {
        String dlqStream = streamSupport.dlqStreamFor(sourceStream);
        streamSupport.xaddWithTrim(commands, dlqStream,
                envelopeFactory.dlqFields(sourceStream, sourceGroup, message, attempts, reason, System.currentTimeMillis()));
        dlqRouted.incrementAndGet();
    }

    record Metrics(long consumed, long failed, long dlqRouted, long reclaimed, int threads, int trackedFailures) {}

    Metrics metrics() {
        return new Metrics(consumedEvents.get(), consumeFailures.get(), dlqRouted.get(), reclaimedMessages.get(),
                subscriberThreads.size(), deliveryFailures.size());
    }
}
