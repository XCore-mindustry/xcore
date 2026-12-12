package org.xcore.plugin.event;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.concurrent.StorageExecutor;
import org.xcore.plugin.permission.RolesWorld;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.ProtocolException;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

class PublicHostResolverTest {

    @Test
    @DisplayName("resolve host address returns configured override without contacting resolver")
    void resolveHostAddress_returnsConfiguredOverrideWithoutContactingResolver() {
        // Arrange
        TomlXcoreConfig config = new TomlXcoreConfig();
        config.server.publicHostOverride = "  play.xcore.example  ";
        Lookup lookup = new Lookup(config);

        // Act
        String resolvedHost = lookup.resolver.resolveHostAddress();

        // Assert
        assertThat(resolvedHost).isEqualTo("play.xcore.example");
        assertThat(lookup.openConnectionCount).isZero();
    }

    @Test
    @DisplayName("resolve host address never blocks the calling thread and caches a background resolution")
    void resolveHostAddress_neverBlocksAndCachesBackgroundResolution() {
        // Arrange
        TomlXcoreConfig config = new TomlXcoreConfig();
        Lookup lookup = new Lookup(config);
        lookup.resolverOutcomes.addLast(new StubHttpURLConnection("198.51.100.24\n"));

        // Act
        String firstResolvedHost = lookup.resolver.resolveHostAddress();
        String secondResolvedHost = lookup.resolver.resolveHostAddress();

        // Assert: the first call cannot have the answer yet, because the lookup was moved
        // off the calling thread. The second reads the cache the background task filled.
        assertThat(firstResolvedHost).isNull();
        assertThat(secondResolvedHost).isEqualTo("198.51.100.24");
        assertThat(lookup.openConnectionCount).isEqualTo(1);
    }

    @Test
    @DisplayName("resolve host address schedules at most one lookup while one is in flight")
    void resolveHostAddress_schedulesAtMostOneLookupWhileInFlight() {
        TomlXcoreConfig config = new TomlXcoreConfig();
        Lookup lookup = new Lookup(config);
        lookup.hold = true;
        lookup.resolverOutcomes.addLast(new StubHttpURLConnection("198.51.100.24\n"));

        lookup.resolver.resolveHostAddress();
        lookup.resolver.resolveHostAddress();
        lookup.resolver.resolveHostAddress();

        assertThat(lookup.scheduledTaskCount).isEqualTo(1);
        assertThat(lookup.openConnectionCount).isZero();
    }

    @Test
    @DisplayName("resolve host address backs off after resolver failure until retry window expires")
    void resolveHostAddress_backsOffAfterResolverFailureUntilRetryWindowExpires() {
        // Arrange
        TomlXcoreConfig config = new TomlXcoreConfig();
        Lookup lookup = new Lookup(config);
        lookup.resolverOutcomes.addLast(new IOException("ipify unavailable"));
        lookup.resolverOutcomes.addLast(new StubHttpURLConnection("203.0.113.7"));

        // Act
        assertThat(lookup.resolver.resolveHostAddress()).isNull();
        lookup.clock.advance(Duration.ofMillis(PublicHostResolver.FAILURE_BACKOFF_MS - 1));
        assertThat(lookup.resolver.resolveHostAddress()).isNull();
        lookup.clock.advance(Duration.ofMillis(1));
        assertThat(lookup.resolver.resolveHostAddress()).isNull();
        // The retry ran in the background; the next call reads the cache it filled.
        assertThat(lookup.resolver.resolveHostAddress()).isEqualTo("203.0.113.7");

        // Assert: the failure suppressed the retry inside the backoff window only.
        assertThat(lookup.openConnectionCount).isEqualTo(2);
    }

    /** Runs lookups inline unless told to hold them, and answers them from a queue instead of the network. */
    private static final class Lookup {
        private final Deque<Object> resolverOutcomes = new ArrayDeque<>();
        private final RolesWorld.MutableClock clock = new RolesWorld.MutableClock();
        private final PublicHostResolver resolver;
        private boolean hold;
        private int scheduledTaskCount;
        private int openConnectionCount;

        private Lookup(TomlXcoreConfig config) {
            StorageExecutor storage = mock(StorageExecutor.class);
            doAnswer(call -> {
                scheduledTaskCount++;
                if (!hold) call.<Runnable>getArgument(0).run();
                return null;
            }).when(storage).execute(any());
            resolver = new PublicHostResolver(config, storage, clock, this::open);
        }

        private HttpURLConnection open() throws Exception {
            openConnectionCount++;
            Object outcome = resolverOutcomes.removeFirst();
            if (outcome instanceof Exception failure) throw failure;
            return (HttpURLConnection) outcome;
        }
    }

    private static final class StubHttpURLConnection extends HttpURLConnection {

        private final byte[] payload;

        private StubHttpURLConnection(String payload) {
            super(createUrl());
            this.payload = payload.getBytes(StandardCharsets.UTF_8);
        }

        @Override
        public void disconnect() {
        }

        @Override
        public boolean usingProxy() {
            return false;
        }

        @Override
        public void connect() {
        }

        @Override
        public InputStream getInputStream() {
            return new ByteArrayInputStream(payload);
        }

        @Override
        public void setRequestMethod(String method) throws ProtocolException {
            this.method = method;
        }

        private static URL createUrl() {
            try {
                return URI.create("https://example.invalid").toURL();
            } catch (Exception ex) {
                throw new IllegalStateException(ex);
            }
        }
    }
}
