package org.xcore.maprenderer.service;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.function.Predicate;

/** A TCP proxy to a local Redis that drops the connection a chosen command arrives on, instead of forwarding it. */
final class CuttingProxy implements AutoCloseable {
    private final ServerSocket listener;
    private final int target;
    private volatile Predicate<String> cut = text -> false;
    private volatile boolean once, refusing;

    CuttingProxy(int target) throws IOException {
        this.target = target;
        listener = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        Thread.ofVirtual().start(this::accept);
    }

    int port() { return listener.getLocalPort(); }

    /** Drops the next connection that sends {@code command}; new connections work at once. */
    void cutOnce(String command) {
        once = true;
        cut = text -> text.contains(command);
    }

    /** Drops the connection that sends {@code command}, and every new one until {@link #restore}. */
    void cutAndRefuse(String command) {
        once = false;
        cut = text -> text.contains(command);
    }

    boolean refusing() { return refusing; }

    void restore() {
        cut = text -> false;
        refusing = false;
    }

    private void accept() {
        while (!listener.isClosed()) {
            try {
                var client = listener.accept();
                if (refusing) {
                    client.close();
                    continue;
                }
                var redis = new Socket(InetAddress.getLoopbackAddress(), target);
                Thread.ofVirtual().start(() -> pump(client, redis, true));
                Thread.ofVirtual().start(() -> pump(redis, client, false));
            } catch (IOException closed) {
                // The listener is closed, or Redis is not up yet.
            }
        }
    }

    private void pump(Socket from, Socket to, boolean commands) {
        byte[] buffer = new byte[64 * 1024];
        try (from; to) {
            for (int read; (read = from.getInputStream().read(buffer)) > 0; ) {
                if (commands && cut.test(new String(buffer, 0, read, StandardCharsets.ISO_8859_1))) {
                    if (once) restore();
                    else refusing = true;
                    return;
                }
                to.getOutputStream().write(buffer, 0, read);
            }
        } catch (IOException dropped) {
            // Either side closed.
        }
    }

    @Override
    public void close() throws IOException { listener.close(); }
}
