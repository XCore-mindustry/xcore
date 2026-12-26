package org.xcore.plugin.service.network;

import org.xcore.plugin.common.PLog;
import io.lettuce.core.RedisClient;
import io.lettuce.core.api.async.RedisAsyncCommands;
import io.lettuce.core.api.sync.RedisCommands;
import jakarta.inject.Singleton;
import lombok.RequiredArgsConstructor;
import org.xcore.plugin.config.TomlXcoreConfig;

import java.net.URI;
import java.time.Duration;

/**
 * Owns the connection to Redis. Every attempt to connect runs on one background thread, which keeps
 * trying until Redis answers: an attempt takes 10 s when the host never does, so nobody else makes one.
 * {@link #disconnect} abandons an attempt that is under way: it may take up to its own timeouts to end,
 * and what it opens is closed, never used.
 * The game thread may call everything here except {@link #connect}, {@link #reconnect},
 * {@link #disconnect} and {@link #awaitClient}.
 */
@Singleton
@RequiredArgsConstructor
public final class RedisConnectionManager {
    /** How long boot or a reload waits for Redis before it goes on without it. */
    private static final Duration CONNECT_WAIT = Duration.ofSeconds(10);
    private static final Duration RETRY_DELAY = Duration.ofSeconds(10);

    private final TomlXcoreConfig config;
    private final RedisTransportHealth transportHealth;

    /** Null while there is no connection. Written under the monitor, which is never held during an attempt. */
    private volatile RedisLink link;
    private Thread connector;
    /** Why the connector's last attempt failed; null until its first one ends. */
    private RuntimeException failure;
    private boolean bootWaitOver;

    /**
     * Connects now unless there is a connection, waiting for at most {@link #CONNECT_WAIT}. After a
     * failure the attempts go on in the background until {@link #disconnect}.
     *
     * @throws RuntimeException when Redis is not connected in time
     */
    public void connect() {
        open(false);
    }

    /**
     * As {@link #connect}, but always makes a new connection. The one that exists serves until the
     * new one replaces it, or until this fails.
     */
    public void reconnect() {
        open(true);
    }

    private void open(boolean replace) {
        RedisLink closing;
        RuntimeException error;
        synchronized (this) {
            if (link != null && !replace) return;
            RedisLink old = link;
            if (connector != null) connector.interrupt();
            startConnector();
            awaitFirstAttempt(old);
            if (link != null && link != old) return;
            error = failure != null ? failure
                    : new IllegalStateException("Redis did not answer within " + CONNECT_WAIT.toSeconds() + " s");
            closing = link;
            link = null;
            transportHealth.markDisconnected();
        }
        if (closing != null) closing.closeLater();
        throw error;
    }

    public void disconnect() {
        RedisLink closing;
        synchronized (this) {
            if (connector != null) connector.interrupt();
            connector = null;
            failure = new IllegalStateException("Redis was disconnected");
            closing = link;
            link = null;
            transportHealth.markDisconnected();
            notifyAll();
        }
        if (closing != null) closing.close();
    }

    /**
     * Returns whether Redis is connected and, if not, makes sure that the attempts to connect are
     * running. Until the first attempt is over, every caller waits for it, whichever thread comes first:
     * a server with a healthy Redis is connected once it has booted.
     */
    public boolean ensureConnected() {
        if (link != null) return true;
        synchronized (this) {
            if (link == null && connector == null) startConnector();
            if (!bootWaitOver) {
                awaitFirstAttempt(null);
                bootWaitOver = true;
            }
            return link != null;
        }
    }

    /** Blocks until Redis is connected. */
    synchronized RedisClient awaitClient() throws InterruptedException {
        while (link == null) wait();
        return link.client();
    }

    public RedisClient client() {
        RedisLink current = link;
        return current == null ? null : current.client();
    }

    public RedisCommands<String, String> commands() {
        RedisLink current = link;
        return current == null ? null : current.connection().sync();
    }

    public RedisCommands<String, byte[]> binaryCommands() {
        RedisLink current = link;
        return current == null ? null : current.binaryConnection().sync();
    }

    public RedisAsyncCommands<String, String> asyncCommands() {
        RedisLink current = link;
        return current == null ? null : current.connection().async();
    }

    public RedisAsyncCommands<String, byte[]> asyncBinaryCommands() {
        RedisLink current = link;
        return current == null ? null : current.binaryConnection().async();
    }

    /** Returns whether the async command connection is already established. */
    public boolean hasAsyncCommands() {
        return link != null;
    }

    static String sanitizeRedisUrl(String redisUrl) {
        if (redisUrl == null || redisUrl.isBlank()) {
            return "(empty)";
        }

        try {
            URI uri = URI.create(redisUrl);
            if (uri.getHost() != null) {
                StringBuilder sanitized = new StringBuilder();
                if (uri.getScheme() != null && !uri.getScheme().isBlank()) {
                    sanitized.append(uri.getScheme()).append("://");
                }
                sanitized.append(uri.getHost());
                if (uri.getPort() >= 0) {
                    sanitized.append(':').append(uri.getPort());
                }
                if (uri.getPath() != null && !uri.getPath().isBlank()) {
                    sanitized.append(uri.getPath());
                }
                if (uri.getQuery() != null && !uri.getQuery().isBlank()) {
                    sanitized.append('?').append(uri.getQuery());
                }
                if (uri.getFragment() != null && !uri.getFragment().isBlank()) {
                    sanitized.append('#').append(uri.getFragment());
                }
                return sanitized.toString();
            }
        } catch (Exception ignored) {
        }

        int schemeIndex = redisUrl.indexOf("://");
        int atIndex = redisUrl.lastIndexOf('@');
        if (schemeIndex >= 0 && atIndex > schemeIndex + 3) {
            return redisUrl.substring(0, schemeIndex + 3) + redisUrl.substring(atIndex + 1);
        }

        return redisUrl;
    }

    /** Waits until the connector has replaced {@code old} or failed once. Releases the monitor meanwhile. */
    private void awaitFirstAttempt(RedisLink old) {
        long deadline = System.nanoTime() + CONNECT_WAIT.toNanos();
        while (link == old && failure == null) {
            long leftMs = (deadline - System.nanoTime()) / 1_000_000;
            if (leftMs <= 0) return;
            try {
                wait(leftMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private void startConnector() {
        failure = null;
        connector = Thread.ofVirtual().name("redis-connector").unstarted(this::connectLoop);
        connector.start();
    }

    private void connectLoop() {
        while (attempt()) {
            try {
                Thread.sleep(RETRY_DELAY);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    /** Returns whether to try again. */
    private boolean attempt() {
        synchronized (this) {
            if (connector != Thread.currentThread()) return false;
            transportHealth.markConnecting();
        }

        String url = config.transport.redis.url;
        RedisLink opened = null;
        RuntimeException error = null;
        try {
            opened = RedisLink.open(url);
        } catch (Throwable e) {
            // An Error too: without this thread nothing would try again.
            error = e instanceof RuntimeException known ? known : new IllegalStateException(e);
        }

        // Disconnected during the attempt, unless this is still the connector.
        RedisLink closing = opened;
        synchronized (this) {
            if (connector == Thread.currentThread()) {
                if (opened != null) {
                    closing = link;
                    link = opened;
                    connector = null;
                    transportHealth.markConnected();
                    PLog.info("Redis connected: url=@", sanitizeRedisUrl(url));
                } else {
                    transportHealth.markUnavailable();
                    if (failure == null) {
                        PLog.warn("Redis backend unavailable, trying again every @ s: @", RETRY_DELAY.toSeconds(), error.getMessage());
                    }
                    failure = error;
                }
                notifyAll();
                if (opened == null) return true;
            }
        }
        if (closing != null) closing.closeLater();
        return false;
    }
}
