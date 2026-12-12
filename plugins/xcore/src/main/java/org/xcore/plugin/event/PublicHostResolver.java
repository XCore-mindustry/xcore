package org.xcore.plugin.event;

import arc.util.Log;
import lombok.RequiredArgsConstructor;
import org.xcore.plugin.concurrent.StorageExecutor;
import org.xcore.plugin.config.TomlXcoreConfig;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicBoolean;

@RequiredArgsConstructor
final class PublicHostResolver {
    static final long FAILURE_BACKOFF_MS = 300_000L;
    private static final String RESOLVER_URL = "https://api.ipify.org";

    private final TomlXcoreConfig config;
    private final StorageExecutor storageExecutor;
    private final Clock clock;
    private final Callable<HttpURLConnection> openConnection;
    private volatile String cachedPublicHost;
    private volatile long nextPublicHostResolveAttemptAtMs;
    private final AtomicBoolean hostResolveInFlight = new AtomicBoolean();

    static HttpURLConnection openConnection() throws Exception {
        return (HttpURLConnection) URI.create(RESOLVER_URL).toURL().openConnection();
    }

    // Heartbeats use the cache while the storage executor performs the lookup.
    String resolveHostAddress() {
        String configuredHost = configuredPublicHostOverride();
        if (configuredHost != null) {
            cachedPublicHost = configuredHost;
            nextPublicHostResolveAttemptAtMs = 0L;
            return configuredHost;
        }

        String cached = cachedPublicHost;
        if (cached != null && !cached.isBlank()) {
            return cached;
        }

        schedulePublicHostResolution();
        return null;
    }

    /** Starts at most one background resolution, subject to the failure backoff. */
    private void schedulePublicHostResolution() {
        long now = clock.millis();
        if (now < nextPublicHostResolveAttemptAtMs) {
            return;
        }
        if (!hostResolveInFlight.compareAndSet(false, true)) {
            return;
        }

        try {
            storageExecutor.execute(this::runPublicHostResolution);
        } catch (RuntimeException rejected) {
            hostResolveInFlight.set(false);
            Log.warn("Could not schedule public host resolution: @", rejected.toString());
        }
    }

    private void runPublicHostResolution() {
        try {
            fetchPublicHost();
        } finally {
            hostResolveInFlight.set(false);
        }
    }

    private void fetchPublicHost() {
        try {
            HttpURLConnection connection = openConnection.call();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(2000);
            connection.setReadTimeout(2000);

            try (InputStream stream = connection.getInputStream()) {
                String host = new String(stream.readAllBytes(), StandardCharsets.UTF_8).trim();
                if (!host.isBlank()) {
                    cachedPublicHost = host;
                    nextPublicHostResolveAttemptAtMs = 0L;
                }
            }
        } catch (Exception ex) {
            Log.warn("Failed to resolve public host via api.ipify.org: @", ex.toString());
            nextPublicHostResolveAttemptAtMs = clock.millis() + FAILURE_BACKOFF_MS;
        }
    }

    private String configuredPublicHostOverride() {
        if (config.server.publicHostOverride == null) {
            return null;
        }

        String normalized = config.server.publicHostOverride.trim();
        return normalized.isEmpty() ? null : normalized;
    }
}
