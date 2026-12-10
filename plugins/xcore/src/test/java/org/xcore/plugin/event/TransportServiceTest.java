package org.xcore.plugin.event;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.concurrent.StorageExecutor;
import org.xcore.plugin.event.transport.CasesTransportHandler;
import org.xcore.plugin.event.transport.ChatTransportHandler;
import org.xcore.plugin.event.transport.DiscordLinkTransportHandler;
import org.xcore.plugin.event.transport.MapImageTransportHandler;
import org.xcore.plugin.event.transport.MapInspectTransportHandler;
import org.xcore.plugin.event.transport.MapListTransportHandler;
import org.xcore.plugin.event.transport.MapTransportHandler;
import org.xcore.plugin.event.transport.RatingTransportHandler;
import org.xcore.plugin.event.transport.ModerationTransportHandler;
import org.xcore.plugin.event.transport.SecurityTransportHandler;
import org.xcore.plugin.permission.RolesWorld;
import org.xcore.plugin.service.NetworkService;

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
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class TransportServiceTest {

    @Test
    void registersAllMapHandlersAtStartupAndAfterReconnect() {
        var maps = mock(MapTransportHandler.class);
        var list = mock(MapListTransportHandler.class);
        var inspect = mock(MapInspectTransportHandler.class);
        var network = mock(NetworkService.class);
        var service = new TransportService(
                mock(ChatTransportHandler.class), mock(DiscordLinkTransportHandler.class),
                mock(ModerationTransportHandler.class), maps, list, inspect,
                mock(RatingTransportHandler.class), mock(SecurityTransportHandler.class),
                network, new TomlXcoreConfig(), mock(StorageExecutor.class),
                mock(CasesTransportHandler.class), mock(MapImageTransportHandler.class), new RolesWorld.MutableClock()
        );

        try {
            service.init();
            verify(maps).registerListeners();
            verify(list).registerListeners();
            verify(inspect).registerListeners();

            var hook = ArgumentCaptor.forClass(Runnable.class);
            verify(network).registerReconnectHook(hook.capture());
            hook.getValue().run();

            verify(maps, times(2)).registerListeners();
            verify(list, times(2)).registerListeners();
            verify(inspect, times(2)).registerListeners();
        } finally {
            service.stop();
        }
    }

    @Test
    @DisplayName("resolve host address returns configured override without contacting resolver")
    void resolveHostAddress_returnsConfiguredOverrideWithoutContactingResolver() {
        // Arrange
        TomlXcoreConfig config = new TomlXcoreConfig();
        config.server.publicHostOverride = "  play.xcore.example  ";
        TestTransportService service = new TestTransportService(config);

        // Act
        String resolvedHost = service.resolveHostAddress();

        // Assert
        assertThat(resolvedHost).isEqualTo("play.xcore.example");
        assertThat(service.openConnectionCount()).isZero();
    }

    @Test
    @DisplayName("resolve host address never blocks the calling thread and caches a background resolution")
    void resolveHostAddress_neverBlocksAndCachesBackgroundResolution() {
        // Arrange
        TomlXcoreConfig config = new TomlXcoreConfig();
        TestTransportService service = new TestTransportService(config);
        service.enqueueConnection(new StubHttpURLConnection("198.51.100.24\n"));

        // Act
        String firstResolvedHost = service.resolveHostAddress();
        String secondResolvedHost = service.resolveHostAddress();

        // Assert: the first call cannot have the answer yet, because the lookup was moved
        // off the calling thread. The second reads the cache the background task filled.
        assertThat(firstResolvedHost).isNull();
        assertThat(secondResolvedHost).isEqualTo("198.51.100.24");
        assertThat(service.openConnectionCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("resolve host address schedules at most one lookup while one is in flight")
    void resolveHostAddress_schedulesAtMostOneLookupWhileInFlight() {
        TomlXcoreConfig config = new TomlXcoreConfig();
        TestTransportService service = new TestTransportService(config);
        service.holdScheduledTasks();
        service.enqueueConnection(new StubHttpURLConnection("198.51.100.24\n"));

        service.resolveHostAddress();
        service.resolveHostAddress();
        service.resolveHostAddress();

        assertThat(service.scheduledTaskCount()).isEqualTo(1);
        assertThat(service.openConnectionCount()).isZero();
    }

    @Test
    @DisplayName("resolve host address backs off after resolver failure until retry window expires")
    void resolveHostAddress_backsOffAfterResolverFailureUntilRetryWindowExpires() {
        // Arrange
        TomlXcoreConfig config = new TomlXcoreConfig();
        TestTransportService service = new TestTransportService(config);
        service.enqueueFailure(new IOException("ipify unavailable"));
        service.enqueueConnection(new StubHttpURLConnection("203.0.113.7"));

        // Act
        assertThat(service.resolveHostAddress()).isNull();
        service.clock.advance(Duration.ofMillis(TransportService.HOST_RESOLUTION_FAILURE_BACKOFF_MS - 1));
        assertThat(service.resolveHostAddress()).isNull();
        service.clock.advance(Duration.ofMillis(1));
        assertThat(service.resolveHostAddress()).isNull();
        // The retry ran in the background; the next call reads the cache it filled.
        assertThat(service.resolveHostAddress()).isEqualTo("203.0.113.7");

        // Assert: the failure suppressed the retry inside the backoff window only.
        assertThat(service.openConnectionCount()).isEqualTo(2);
    }

    /** Runs lookups inline unless told to hold them, and answers them from a queue instead of the network. */
    private static final class TestTransportService extends TransportService {

        private final Deque<Object> resolverOutcomes = new ArrayDeque<>();
        private final List<Runnable> scheduled;
        private final AtomicBoolean hold;
        private final RolesWorld.MutableClock clock;
        private int openConnectionCount;

        private TestTransportService(TomlXcoreConfig config) {
            this(config, new ArrayList<>(), new AtomicBoolean(), new RolesWorld.MutableClock());
        }

        private TestTransportService(TomlXcoreConfig config, List<Runnable> scheduled, AtomicBoolean hold,
                                     RolesWorld.MutableClock clock) {
            super(
                    mock(ChatTransportHandler.class),
                    mock(DiscordLinkTransportHandler.class),
                    mock(ModerationTransportHandler.class),
                    mock(MapTransportHandler.class),
                    mock(MapListTransportHandler.class),
                    mock(MapInspectTransportHandler.class),
                    mock(RatingTransportHandler.class),
                    mock(SecurityTransportHandler.class),
                    mock(NetworkService.class),
                    config,
                    storage(scheduled, hold),
                    mock(CasesTransportHandler.class),
                    mock(MapImageTransportHandler.class),
                    clock
            );
            this.scheduled = scheduled;
            this.hold = hold;
            this.clock = clock;
        }

        /** A storage executor that records each task and runs it at once unless {@code hold} is set. */
        private static StorageExecutor storage(List<Runnable> scheduled, AtomicBoolean hold) {
            StorageExecutor storage = mock(StorageExecutor.class);
            doAnswer(call -> {
                Runnable task = call.getArgument(0);
                scheduled.add(task);
                if (!hold.get()) {
                    task.run();
                }
                return null;
            }).when(storage).execute(any());
            return storage;
        }

        private void holdScheduledTasks() {
            hold.set(true);
        }

        private int scheduledTaskCount() {
            return scheduled.size();
        }

        private void enqueueConnection(HttpURLConnection connection) {
            resolverOutcomes.addLast(connection);
        }

        private void enqueueFailure(Exception failure) {
            resolverOutcomes.addLast(failure);
        }

        private int openConnectionCount() {
            return openConnectionCount;
        }

        @Override
        protected HttpURLConnection openPublicHostConnection() throws Exception {
            openConnectionCount++;
            Object outcome = resolverOutcomes.removeFirst();
            if (outcome instanceof Exception failure) {
                throw failure;
            }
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
