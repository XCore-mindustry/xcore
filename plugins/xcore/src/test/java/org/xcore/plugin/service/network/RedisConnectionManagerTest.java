package org.xcore.plugin.service.network;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.xcore.plugin.config.TomlXcoreConfig;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RedisConnectionManagerTest {

    @Test
    @DisplayName("a Redis that refuses is tried once, not once for every caller")
    @Timeout(30)
    void ensureConnected_makesOneAttemptForAllCallers() throws IOException {
        try (var host = new FakeHost(Socket::close)) {
            var manager = manager(host);

            for (int i = 0; i < 40; i++) assertThat(manager.ensureConnected()).isFalse();

            assertThat(host.accepted).hasSize(1);
            manager.disconnect();
        }
    }

    @Test
    @DisplayName("while a Redis that never answers is being tried, only the first callers wait for it")
    @Timeout(30)
    void silentHost_blocksNeitherReadersNorDisconnect() throws Exception {
        try (var host = new FakeHost(_ -> { })) {
            var manager = manager(host);
            List<CompletableFuture<Boolean>> boot = IntStream.range(0, 5)
                    .mapToObj(_ -> CompletableFuture.supplyAsync(manager::ensureConnected, Thread::startVirtualThread)).toList();
            waitFor(Duration.ofSeconds(5), () -> !host.accepted.isEmpty());

            // What the game thread asks before every publish.
            assertThat(CompletableFuture.supplyAsync(manager::hasAsyncCommands).get(1, TimeUnit.SECONDS)).isFalse();
            assertThat(host.accepted).hasSize(1);

            CompletableFuture.runAsync(manager::disconnect).get(1, TimeUnit.SECONDS);
            for (var caller : boot) assertThat(caller.get(1, TimeUnit.SECONDS)).isFalse();
        }
    }

    @Test
    @DisplayName("connect reports why Redis is unavailable")
    @Timeout(30)
    void connect_throwsWhenRedisRefuses() throws IOException {
        try (var host = new FakeHost(Socket::close)) {
            var manager = manager(host);

            assertThatThrownBy(manager::connect).isInstanceOf(RuntimeException.class);
            assertThat(manager.hasAsyncCommands()).isFalse();
            manager.disconnect();
        }
    }

    @Test
    @DisplayName("connect after a failed attempt tries again at once, not when the next attempt is due")
    @Timeout(30)
    void connect_doesNotWaitForTheNextAttempt() throws IOException {
        try (var host = new FakeHost(Socket::close)) {
            var manager = manager(host);
            assertThat(manager.ensureConnected()).isFalse();

            long started = System.nanoTime();
            assertThatThrownBy(manager::connect).isInstanceOf(RuntimeException.class);

            assertThat(host.accepted).hasSize(2);
            assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(5));
            manager.disconnect();
        }
    }

    @Test
    @DisplayName("sanitizeRedisUrl removes embedded credentials")
    void sanitizeRedisUrl_removesEmbeddedCredentials() {
        String sanitized = RedisConnectionManager.sanitizeRedisUrl("redis://user:secret@example.com:6379/0");

        assertThat(sanitized).isEqualTo("redis://example.com:6379/0");
        assertThat(sanitized).doesNotContain("secret");
        assertThat(sanitized).doesNotContain("user@");
    }

    @Test
    @DisplayName("sanitizeRedisUrl keeps host details for plain URLs")
    void sanitizeRedisUrl_keepsHostDetailsForPlainUrls() {
        String sanitized = RedisConnectionManager.sanitizeRedisUrl("redis://127.0.0.1:6379/1");

        assertThat(sanitized).isEqualTo("redis://127.0.0.1:6379/1");
    }

    private static void waitFor(Duration limit, BooleanSupplier condition) {
        long deadline = System.nanoTime() + limit.toNanos();
        while (!condition.getAsBoolean()) {
            assertThat(System.nanoTime()).as("waited too long").isLessThan(deadline);
            LockSupport.parkNanos(20_000_000);
        }
    }

    private static RedisConnectionManager manager(FakeHost host) {
        var config = new TomlXcoreConfig();
        config.transport.redis.url = "redis://127.0.0.1:" + host.server.getLocalPort();
        return new RedisConnectionManager(config, new RedisTransportHealth());
    }

    /** Accepts connections and never speaks Redis. */
    private static final class FakeHost implements AutoCloseable {
        private final ServerSocket server = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        private final List<Socket> accepted = new CopyOnWriteArrayList<>();

        private interface OnAccept {
            void run(Socket socket) throws IOException;
        }

        FakeHost(OnAccept onAccept) throws IOException {
            Thread.startVirtualThread(() -> {
                try {
                    while (true) {
                        Socket socket = server.accept();
                        accepted.add(socket);
                        onAccept.run(socket);
                    }
                } catch (IOException closed) {
                    // The test is over.
                }
            });
        }

        @Override
        public void close() throws IOException {
            server.close();
            for (Socket socket : accepted) socket.close();
        }
    }
}
