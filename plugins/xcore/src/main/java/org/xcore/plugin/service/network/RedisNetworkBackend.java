package org.xcore.plugin.service.network;

import arc.func.Cons;
import arc.util.Log;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.lettuce.core.api.async.RedisAsyncCommands;
import io.lettuce.core.api.sync.RedisCommands;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.inject.Singleton;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.protocol.generated.messages.discord.DiscordMessages.DiscordAccountOperationRequestV1;
import org.xcore.protocol.generated.runtime.ProtocolPayload;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;

@Singleton
public final class RedisNetworkBackend {
    public abstract static class Subscription<T> {
        public abstract void call(T object);
        public abstract boolean unsubscribe();
    }

    public abstract static class RequestSubscription<T> {
        public abstract void cancel();
    }
    private final TomlXcoreConfig config;
    private final Gson gson;
    private final RedisProtocolRouteAdapter router;
    private final RedisEnvelopeFactory envelopeFactory;
    private final RedisStreamSupport streamSupport;
    private final RedisRpcTracker rpcTracker;
    private final RedisConnectionManager connectionManager;
    private final RedisTransportHealth transportHealth;
    private final RedisStreamConsumers consumers;
    private boolean publishWarningLogged;
    private final List<RedisRequestHandle<?>> requestHandles = new CopyOnWriteArrayList<>();
    private final AtomicLong publishedEvents = new AtomicLong();
    private final AtomicLong publishFailures = new AtomicLong();
    private final AtomicLong rpcRequests = new AtomicLong();
    private final AtomicLong rpcResponses = new AtomicLong();
    private final AtomicLong rpcTimeouts = new AtomicLong();

    @Inject
    public RedisNetworkBackend(TomlXcoreConfig config,
                               @Named("redis") Gson gson,
                               RedisProtocolRouteAdapter router,
                               RedisStreamSupport streamSupport,
                               RedisRpcTracker rpcTracker,
                               RedisConnectionManager connectionManager,
                               RedisTransportHealth transportHealth) {
        this.config = config;
        this.gson = gson;
        this.router = router;
        this.streamSupport = streamSupport;
        this.rpcTracker = rpcTracker;
        this.connectionManager = connectionManager;
        this.transportHealth = transportHealth;
        this.envelopeFactory = new RedisEnvelopeFactory(config, gson);
        this.consumers = new RedisStreamConsumers(config, gson, router, envelopeFactory, streamSupport,
                rpcTracker, connectionManager, transportHealth);
    }

    public static Gson createRedisGson() {
        return new GsonBuilder()
                .registerTypeAdapterFactory(new ProtocolEnumAdapterFactory())
                .registerTypeAdapter(Instant.class, (com.google.gson.JsonSerializer<Instant>)
                        (src, typeOfSrc, context) -> src == null ? null : new com.google.gson.JsonPrimitive(src.toString()))
                .registerTypeAdapter(Instant.class, (com.google.gson.JsonDeserializer<Instant>)
                        (json, typeOfT, context) -> json == null || json.isJsonNull()
                                ? null
                                : Instant.parse(json.getAsString()))
                .create();
    }

    /** Account operations answer only the web and the bot, each on its own reply stream. */
    static boolean isAllowedAccountReply(String requester, String replyTo) {
        return "web".equals(requester) && "xcore:rpc:resp:web".equals(replyTo)
                || "discord-bot".equals(requester) && "xcore:rpc:resp:discord".equals(replyTo);
    }

    /**
     * Linked-account reports and warns are for the bot alone, on its own reply stream. The website may
     * append to the request streams too, but its credential cannot read that stream.
     */
    static boolean isAllowedBotReply(String requester, String replyTo) {
        return "discord-bot".equals(requester) && "xcore:rpc:resp:discord".equals(replyTo);
    }

    /**
     * Blocking: ends all subscriptions and requests and makes a new connection with the current
     * settings. Events go out over the old one until then.
     */
    public void connect() {
        endSubscriptions();
        connectionManager.reconnect();
    }

    public void disconnect() {
        endSubscriptions();
        connectionManager.disconnect();
    }

    private void endSubscriptions() {
        consumers.interruptSubscribers();
        for (RedisRequestHandle<?> requestHandle : new ArrayList<>(requestHandles)) {
            requestHandle.cancel();
        }
        requestHandles.clear();
        consumers.reset();
    }

    public void send(Object event) {
        if (!connectionManager.hasAsyncCommands()) {
            return;
        }

        try {
            var route = router.route(event, config.server.name);
            long now = System.currentTimeMillis();
            String payloadJson = payloadJson(event);
            RedisAsyncCommands<String, String> asyncCommands = connectionManager.asyncCommands();
            if (asyncCommands == null) {
                return;
            }

            streamSupport.xaddWithTrimAsync(asyncCommands, route.streamKey(), envelopeFactory.eventFields(route, payloadJson, now))
                    .whenComplete((messageId, error) -> {
                        if (error != null) {
                            publishFailures.incrementAndGet();
                            if (!publishWarningLogged) {
                                publishWarningLogged = true;
                                Log.warn("Redis publish failed: @", error.getMessage());
                            }
                        } else {
                            publishedEvents.incrementAndGet();
                            publishWarningLogged = false;
                        }
                    });
        } catch (Exception e) {
            publishFailures.incrementAndGet();
            if (!publishWarningLogged) {
                publishWarningLogged = true;
                Log.warn("Redis publish failed: @", e.getMessage());
            }
        }
    }

    /**
     * Publishes an event and waits until Redis has stored it. Blocking; for the few events
     * whose sender must know they were not lost.
     *
     * @throws IllegalStateException when Redis is unavailable, refuses the event or does not
     *                               confirm it within {@code timeout}
     */
    public void sendAwait(Object event, Duration timeout) {
        RedisAsyncCommands<String, String> asyncCommands =
                connectionManager.hasAsyncCommands() ? connectionManager.asyncCommands() : null;
        if (asyncCommands == null) {
            publishFailures.incrementAndGet();
            throw new IllegalStateException("Redis is not connected");
        }
        try {
            var route = router.route(event, config.server.name);
            streamSupport.xaddWithTrimAsync(asyncCommands, route.streamKey(),
                            envelopeFactory.eventFields(route, payloadJson(event), System.currentTimeMillis()))
                    .get(timeout.toMillis(), TimeUnit.MILLISECONDS);
            publishedEvents.incrementAndGet();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            publishFailures.incrementAndGet();
            throw new IllegalStateException("Interrupted while publishing to Redis", e);
        } catch (ExecutionException | TimeoutException | RuntimeException e) {
            publishFailures.incrementAndGet();
            throw new IllegalStateException("Redis publish was not confirmed: " + e, e);
        }
    }

    /** Subscribes to an event type. While Redis is down the subscription waits, and starts when it is back. */
    public <T> Subscription<T> subscribe(Class<T> type, Cons<T> listener) {
        if (!supportsSubscribeType(type)) {
            throw new UnsupportedOperationException("Redis subscribe does not support type: " + type.getName());
        }
        List<String> streams = router.subscribeStreamsFor(type, config.server.name);
        if (streams.isEmpty()) {
            throw new UnsupportedOperationException("Redis subscribe has no stream mapping for type: " + type.getName());
        }

        return consumers.subscribe(streams, type, listener);
    }

    public <REQ, RES> RequestSubscription<RES> request(REQ request, Cons<RES> listener, Runnable timeout) {
        if (!supportsRequestType(request.getClass())) {
            throw new UnsupportedOperationException("Redis request does not support type: " + request.getClass().getName());
        }
        if (!ensureConnected()) {
            throw new IllegalStateException("Redis backend is unavailable for request");
        }

        Class<?> responseType = router.responseTypeForRequest(request.getClass());
        RedisRequestHandle<RES> requestHandle = new RedisRequestHandle<>(null);
        requestHandles.add(requestHandle);
        requestHandle.onFinish(() -> requestHandles.remove(requestHandle));
        if (responseType == null) {
            timeout.run();
            requestHandle.markFinished();
            return requestHandle;
        }

        var route = router.route(request, config.server.name);
        String derivedReplyTo = router.responseStreamKeyForRequest(request, config.server.name, config.server.name);
        String replyTo = (derivedReplyTo == null || derivedReplyTo.isBlank())
                ? "xcore:rpc:resp:" + config.server.name
                : derivedReplyTo;
        String correlationId = UUID.randomUUID().toString();
        long now = System.currentTimeMillis();
        long timeoutMs = request instanceof DiscordAccountOperationRequestV1 ? 10_000L : 5_000L;

        CountDownLatch listenerReady = new CountDownLatch(1);
        Thread awaitThread = Thread.ofVirtual().name("redis-rpc-await-" + request.getClass().getSimpleName()).start(() ->
                awaitRpcResponse(replyTo, correlationId, responseType, listener, timeout, timeoutMs, listenerReady, requestHandle)
        );
        requestHandle.bindWorker(awaitThread);

        try {
            listenerReady.await(1, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            requestHandle.cancel();
            return requestHandle;
        }

        if (requestHandle.isCancelled()) {
            return requestHandle;
        }

        String requestJson = payloadJson(request);
        RedisCommands<String, String> commands = connectionManager.commands();
        try {
            streamSupport.xaddWithTrim(commands, route.streamKey(),
                    envelopeFactory.rpcRequestFields(route, requestJson, replyTo, correlationId, now, timeoutMs));
            rpcRequests.incrementAndGet();
        } catch (RuntimeException e) {
            requestHandle.cancel();
            throw e;
        }

        return requestHandle;
    }

    public String requester(Object request) {
        return rpcTracker.requester(request);
    }

    public void respond(Object request, Object response) {
        sendRpcResponse(request, context ->
                envelopeFactory.rpcResponseFields(context, payloadJson(response), System.currentTimeMillis()));
    }

    /** Answers a request with a failure the caller can tell apart from a successful reply. */
    public void respondError(Object request, String errorCode, String errorMessage) {
        sendRpcResponse(request, context ->
                envelopeFactory.rpcErrorFields(context, errorCode, errorMessage, System.currentTimeMillis()));
    }

    private void sendRpcResponse(Object request,
                                 java.util.function.Function<RedisRpcTracker.RpcInboundContext, Map<String, String>> fields) {
        RedisRpcTracker.RpcInboundContext context = rpcTracker.take(request);
        if (context == null) {
            Log.warn("Redis respond context is missing for request: @", request.getClass().getName());
            return;
        }
        if (!connectionManager.hasAsyncCommands()) {
            return;
        }

        try {
            RedisAsyncCommands<String, String> asyncCommands = connectionManager.asyncCommands();
            if (asyncCommands == null) {
                return;
            }

            streamSupport.xaddWithTrimAsync(asyncCommands, context.replyTo(), fields.apply(context))
                    .whenComplete((messageId, error) -> {
                        if (error == null) {
                            rpcResponses.incrementAndGet();
                        } else {
                            Log.warn("Redis RPC response send failed: @", error.getMessage());
                        }
                    });
        } catch (RuntimeException e) {
            Log.warn("Redis RPC response failed before dispatch: @", e.getMessage());
            throw e;
        }
    }

    public boolean supportsSubscribeType(Class<?> type) {
        if (router.isReadOnlyType(type)) {
            return true;
        }
        if (router.isRpcRequestType(type)) {
            return true;
        }
        return router.isMutatingType(type);
    }

    public boolean supportsRequestType(Class<?> type) {
        return router.isRpcRequestType(type) && ensureConnected();
    }

    public <T> T withCommands(java.util.function.Function<RedisCommands<String, String>, T> operation, T fallback) {
        if (!ensureConnected()) {
            return fallback;
        }

        try {
            return operation.apply(connectionManager.commands());
        } catch (Exception e) {
            Log.warn("Redis direct command failed: @", e.getMessage());
            return fallback;
        }
    }

    /**
     * Executes a native Lettuce async operation without blocking the caller.
     * Availability failures are represented as the supplied fallback value;
     * command failures remain visible on the returned stage.
     */
    public <T> CompletionStage<T> withAsyncCommands(
            java.util.function.Function<RedisAsyncCommands<String, String>, CompletionStage<T>> operation,
            T fallback) {
        RedisAsyncCommands<String, String> asyncCommands = connectionManager.asyncCommands();
        if (asyncCommands == null) {
            return CompletableFuture.completedFuture(fallback);
        }

        try {
            CompletionStage<T> stage = operation.apply(asyncCommands);
            return stage == null ? CompletableFuture.completedFuture(fallback) : stage;
        } catch (Exception e) {
            Log.warn("Redis async command failed before dispatch: @", e.getMessage());
            return CompletableFuture.failedFuture(e);
        }
    }

    public <T> T withBinaryCommands(java.util.function.Function<RedisCommands<String, byte[]>, T> operation, T fallback) {
        if (!ensureConnected()) {
            return fallback;
        }

        try {
            return operation.apply(connectionManager.binaryCommands());
        } catch (Exception e) {
            Log.warn("Redis binary command failed: @", e.getMessage());
            return fallback;
        }
    }

    public boolean supportsRespond(Object request) {
        return rpcTracker.contains(request);
    }

    private String payloadJson(Object event) {
        if (event instanceof ProtocolPayload protocolPayload) {
            return gson.toJson(protocolPayload.toPayload());
        }
        return gson.toJson(event);
    }

    /**
     * Returns whether Redis is connected; if not, it is connected in the background.
     * Only calls made while the server boots wait, for the first attempt.
     */
    public boolean ensureConnected() {
        return connectionManager.ensureConnected();
    }

    private <T> void awaitRpcResponse(String replyTo,
                                      String correlationId,
                                      Class<?> responseType,
                                      Cons<T> listener,
                                      Runnable timeout,
                                      long timeoutMs,
                                      CountDownLatch listenerReady,
                                      RedisRequestHandle<T> requestHandle) {
        rpcTracker.awaitResponse(connectionManager.client(), replyTo, correlationId, responseType, listener, timeout, timeoutMs, listenerReady, rpcTimeouts, requestHandle);
    }

    public Map<String, Long> metricsSnapshot() {
        var delivery = consumers.metrics();
        Map<String, Long> metrics = new LinkedHashMap<>();
        metrics.put("published_events", publishedEvents.get());
        metrics.put("publish_failures", publishFailures.get());
        metrics.put("consumed_events", delivery.consumed());
        metrics.put("consume_failures", delivery.failed());
        metrics.put("rpc_requests", rpcRequests.get());
        metrics.put("rpc_responses", rpcResponses.get());
        metrics.put("rpc_timeouts", rpcTimeouts.get());
        metrics.put("dlq_routed", delivery.dlqRouted());
        metrics.put("reclaimed_messages", delivery.reclaimed());
        metrics.put("active_subscriber_threads", (long) delivery.threads());
        metrics.put("active_request_handles", (long) requestHandles.size());
        metrics.put("pending_rpc_contexts", (long) rpcTracker.size());
        metrics.put("tracked_failures", (long) delivery.trackedFailures());
        RedisTransportHealth.Snapshot snapshot = transportHealth.snapshot();
        metrics.put("redis_available", snapshot.available() ? 1L : 0L);
        metrics.put("redis_lifecycle_connected", snapshot.lifecycleState() == RedisTransportHealth.LifecycleState.CONNECTED ? 1L : 0L);
        metrics.put("redis_last_connect_attempt_at", snapshot.lastConnectAttemptAt());
        metrics.put("redis_last_connected_at", snapshot.lastConnectedAt());
        metrics.put("redis_last_disconnected_at", snapshot.lastDisconnectedAt());
        return metrics;
    }
}
