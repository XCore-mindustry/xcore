package org.xcore.plugin.service.network;

import io.lettuce.core.RedisClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.xcore.plugin.config.TomlXcoreConfig;
import org.xcore.plugin.service.NetworkService;
import org.xcore.protocol.generated.messages.chat.ChatMessages.ChatGlobalV1;
import org.xcore.protocol.generated.messages.maps.MapsMessages.MapsLoadCommandV1;
import org.xcore.protocol.generated.messages.server.ServerMessages.ServerCommandExecuteCommandV1;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
class RedisOutageIntegrationTest {

    @Container
    private static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2-alpine")
            .withExposedPorts(6379);

    @Test
    @DisplayName("subscriptions made while Redis is down start once each when it returns, even if it goes away again at once")
    @Timeout(90)
    void subscriptionsStartOnceWhenRedisReturns() throws IOException {
        int port = freePort();
        var config = new TomlXcoreConfig();
        config.server.name = "outage";
        config.transport.redis.url = "redis://127.0.0.1:" + port;
        config.transport.redis.reclaim.enabled = false;
        var backend = RedisNetworkBackendFixture.create(config);
        var network = new NetworkService(backend);
        var received = new CopyOnWriteArrayList<String>();
        network.init();
        network.subscribe(MapsLoadCommandV1.class, _ -> { });
        network.subscribe(ServerCommandExecuteCommandV1.class, _ -> { });
        network.subscribe(ChatGlobalV1.class, event -> received.add(event.message()));
        var cancelled = network.subscribe(ChatGlobalV1.class, _ -> received.add("cancelled"));
        assertThat(cancelled.unsubscribe()).isTrue();

        String real = "redis://" + REDIS.getHost() + ":" + REDIS.getMappedPort(6379);
        // The first two connections are the backend's own; the subscriptions' connections are cut off.
        try (var link = new Link(port, 2); var client = RedisClient.create(real); var redis = client.connect()) {
            waitFor(Duration.ofSeconds(30), () -> link.refused.get() >= 3);
            assertThat(backend.ensureConnected()).isTrue();
            link.allowed = Integer.MAX_VALUE;

            waitFor(Duration.ofSeconds(20), () -> readers(redis.sync().clientList()) == 3);
            network.post(new ChatGlobalV1("player", "hello", "outage"));

            waitFor(Duration.ofSeconds(10), () -> !received.isEmpty());
            LockSupport.parkNanos(Duration.ofSeconds(3).toNanos());
            assertThat(received).containsExactly("hello");
            assertThat(readers(redis.sync().clientList())).isEqualTo(3);
            network.disconnect();
            waitFor(Duration.ofSeconds(5), () -> readers(redis.sync().clientList()) == 0);
        }
    }

    @Test
    @DisplayName("whichever thread asks first, every caller at boot finds a healthy Redis connected")
    @Timeout(60)
    void everyCallerAtBootWaitsForTheFirstAttempt() {
        for (int round = 0; round < 5; round++) {
            var config = new TomlXcoreConfig();
            config.transport.redis.url = "redis://" + REDIS.getHost() + ":" + REDIS.getMappedPort(6379);
            var backend = RedisNetworkBackendFixture.create(config);
            var telemetry = CompletableFuture.supplyAsync(backend::ensureConnected, Thread::startVirtualThread);

            assertThat(backend.ensureConnected()).isTrue();
            assertThat(telemetry.join()).isTrue();
            backend.disconnect();
        }
    }

    @Test
    @DisplayName("events go out during a reload, a reload that fails leaves nothing connected, and the next one works")
    @Timeout(90)
    void eventsGoOutDuringAReload() throws Exception {
        String real = "redis://" + REDIS.getHost() + ":" + REDIS.getMappedPort(6379);
        var config = new TomlXcoreConfig();
        config.server.name = "reload";
        config.transport.redis.url = real;
        var backend = RedisNetworkBackendFixture.create(config);
        var network = new NetworkService(backend);
        network.init();
        try (var silent = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
             var client = RedisClient.create(real); var redis = client.connect()) {
            long own = redis.sync().clientList().lines().count() - 2;
            config.transport.redis.url = "redis://127.0.0.1:" + silent.getLocalPort();
            var reload = CompletableFuture.supplyAsync(network::reloadBackend, Thread::startVirtualThread);
            try (var _ = silent.accept()) {
                for (int i = 0; i < 20; i++) network.postAwait(new ChatGlobalV1("player", "line " + i, "reload"));
                assertThat(reload).isNotDone();
                assertThat(reload.get(30, TimeUnit.SECONDS)).isFalse();
            }
            assertThat(backend.withCommands(commands -> true, false)).isFalse();
            waitFor(Duration.ofSeconds(15), () -> redis.sync().clientList().lines().count() == own);

            config.transport.redis.url = real;
            assertThat(network.reloadBackend()).isTrue();

            // An event is on its way, not yet confirmed, when the connections change.
            assertThat(REDIS.execInContainer("redis-cli", "client", "pause", "2000", "write").getExitCode()).isZero();
            var event = CompletableFuture.runAsync(
                    () -> network.postAwait(new ChatGlobalV1("player", "during", "reload")), Thread::startVirtualThread);
            waitFor(Duration.ofSeconds(1), () -> redis.sync().info("clients").contains("blocked_clients:1"));
            assertThat(network.reloadBackend()).isTrue();
            assertThat(event).isNotDone().succeedsWithin(Duration.ofSeconds(5));
            // The replaced connections are closed.
            waitFor(Duration.ofSeconds(15), () -> redis.sync().clientList().lines().count() == own + 2);
            network.disconnect();
            // The other tests read the same streams from their start.
            redis.sync().flushall();
        }
    }

    private static void waitFor(Duration limit, BooleanSupplier condition) {
        long deadline = System.nanoTime() + limit.toNanos();
        while (!condition.getAsBoolean()) {
            assertThat(System.nanoTime()).as("waited too long").isLessThan(deadline);
            LockSupport.parkNanos(20_000_000);
        }
    }

    private static long readers(String clients) {
        return clients.lines().filter(line -> line.contains("cmd=xreadgroup")).count();
    }

    private static int freePort() throws IOException {
        try (var socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            return socket.getLocalPort();
        }
    }

    /** Forwards the first {@link #allowed} connections to the real Redis and closes the others. */
    private static final class Link implements AutoCloseable {
        private final ServerSocket server = new ServerSocket();
        private final List<Socket> sockets = new CopyOnWriteArrayList<>();
        private final AtomicInteger refused = new AtomicInteger();
        private volatile int allowed;

        Link(int port, int allowed) throws IOException {
            this.allowed = allowed;
            server.setReuseAddress(true);
            server.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), port));
            Thread.startVirtualThread(this::accept);
        }

        private void accept() {
            try {
                for (int accepted = 0; true; ) {
                    Socket near = server.accept();
                    if (accepted >= allowed) {
                        near.close();
                        refused.incrementAndGet();
                        continue;
                    }
                    accepted++;
                    Socket far = new Socket(REDIS.getHost(), REDIS.getMappedPort(6379));
                    sockets.addAll(List.of(near, far));
                    Thread.startVirtualThread(() -> pump(near, far));
                    Thread.startVirtualThread(() -> pump(far, near));
                }
            } catch (IOException closed) {
                // The test is over.
            }
        }

        private static void pump(Socket from, Socket to) {
            try (from; to) {
                from.getInputStream().transferTo(to.getOutputStream());
            } catch (IOException closed) {
                // The other direction ended first.
            }
        }

        @Override
        public void close() throws IOException {
            server.close();
            for (Socket socket : sockets) socket.close();
        }
    }
}
