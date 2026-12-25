package org.xcore.plugin.service;

import arc.func.Cons;
import org.xcore.plugin.common.PLog;
import org.xcore.plugin.service.network.RedisNetworkBackend.Subscription;
import org.xcore.plugin.service.network.RedisNetworkBackend.RequestSubscription;
import io.avaje.inject.PostConstruct;
import io.avaje.inject.PreDestroy;
import jakarta.inject.Singleton;
import org.xcore.plugin.service.network.RedisNetworkBackend;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

@Singleton
public class NetworkService {
    private static final Duration PUBLISH_CONFIRM_TIMEOUT = Duration.ofSeconds(3);

    private final RedisNetworkBackend backend;
    private final List<Runnable> reconnectHooks = new CopyOnWriteArrayList<>();
    private volatile boolean deferredNoticeLogged;

    public NetworkService(RedisNetworkBackend backend) {
        this.backend = backend;
    }

    @PostConstruct
    public void init() {
        backend.ensureConnected();
    }

    /**
     * Blocking: closes the connection to Redis and makes a new one with the current settings.
     * When Redis does not answer, the subscriptions are registered anyway and wait for it.
     */
    public synchronized boolean reloadBackend() {
        backend.disconnect();
        deferredNoticeLogged = false;
        try {
            backend.connect();
        } catch (Exception e) {
            PLog.err("Failed to reload Redis transport backend", e);
            backend.disconnect();
            replayReconnectHooks();
            return false;
        }
        try {
            replayReconnectHooks();
            return true;
        } catch (Exception e) {
            PLog.err("Failed to reload Redis transport backend", e);
            backend.disconnect();
            return false;
        }
    }

    public void registerReconnectHook(Runnable hook) {
        if (!reconnectHooks.contains(hook)) {
            reconnectHooks.add(hook);
        }
    }

    public void unregisterReconnectHook(Runnable hook) {
        reconnectHooks.remove(hook);
    }

    @PreDestroy
    public void disconnect() {
        backend.disconnect();
    }

    public void post(Object event) {
        backend.send(event);
    }

    /**
     * Blocking. Publishes an event and returns once Redis has stored it, for events that are
     * retried until they get through; {@link #post} gives no such answer.
     *
     * @throws IllegalStateException when the event could not be confirmed
     */
    public void postAwait(Object event) {
        backend.sendAwait(event, PUBLISH_CONFIRM_TIMEOUT);
    }

    public <T> Subscription<T> subscribe(Class<T> type, Cons<T> listener) {
        if (backend.ensureConnected()) {
            deferredNoticeLogged = false;
        } else {
            logDeferred("subscription", type.getSimpleName());
        }
        return backend.subscribe(type, listener);
    }

    public <REQ, RES> RequestSubscription<RES> request(REQ request, Cons<RES> listener, Runnable timeout) {
        if (!backend.ensureConnected()) {
            logDeferred("request listener", request.getClass().getSimpleName());
            return new RequestSubscription<>() {
                @Override
                public void cancel() {
                    // no-op: backend unavailable, listener deferred until reconnect
                }
            };
        }
        return backend.request(request, listener, timeout);
    }

    /**
     * Logs the first degraded subscription loudly (operators must know which
     * systems stop functioning without Redis) and stays quiet afterwards —
     * every handler would otherwise repeat the same wall of warnings at boot.
     * The flag resets on any successful (re)connect.
     */
    private void logDeferred(String kind, String typeName) {
        if (deferredNoticeLogged) {
            PLog.debugTag("Transport", "Redis still unavailable: @ for '@' stays deferred", kind, typeName);
            return;
        }
        deferredNoticeLogged = true;
        PLog.errTag(
                "Transport",
                "Redis transport unavailable: @ for '@' is not active. "
                        + "Cross-server chat, Discord moderation/badge sync and map sync are DISABLED "
                        + "until Redis answers. The server keeps trying to connect.",
                kind,
                typeName);
    }

    public String requester(Object request) {
        return backend.requester(request);
    }

    public void respond(Object request, Object response) {
        backend.respond(request, response);
    }

    /** Answers an RPC request with a failure; the caller sees it as an error, not as a response. */
    public void respondError(Object request, String errorCode, String errorMessage) {
        backend.respondError(request, errorCode, errorMessage);
    }

    public String backendName() {
        return backend.getClass().getSimpleName();
    }

    private void replayReconnectHooks() {
        for (Runnable hook : reconnectHooks) {
            hook.run();
        }
    }
}
