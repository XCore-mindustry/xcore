import "server-only";
import { subscribe } from "node:diagnostics_channel";
import type { ServerResponse } from "node:http";
import type { Socket } from "node:net";

/** Longer than a request takes to follow its connection, so one that is on its way is still answered. */
const GRACE_MS = 500;

/**
 * Lets the process end soon after it is asked to stop, without cutting a request. Next waits for
 * `server.close()`, and that waits for two kinds of connections longer than it has to:
 *
 * - One that never sent a request does not count as idle, so it is waited for without a limit.
 *   Caddy leaves such a connection now and then when a visitor goes away while a page loads.
 * - One that was busy at the signal stays open for the next request, and with enough visitors
 *   there always is one. Those requests are answered, and their connections closed after it.
 */
export function finishConnectionsOnStop() {
  const sockets = new Set<Socket>();
  subscribe("net.server.socket", (message) => {
    const { socket } = message as { socket: Socket };
    sockets.add(socket);
    socket.once("close", () => sockets.delete(socket));
  });
  const closeUnused = () => {
    for (const socket of sockets) if (socket.bytesRead === 0) socket.destroy();
  };
  // The signals Next stops on.
  for (const signal of ["SIGTERM", "SIGINT"] as const)
    process.once(signal, () => {
      subscribe("http.server.request.start", (message) => {
        (message as { response: ServerResponse }).response.setHeader("Connection", "close");
      });
      // After a busy moment timers run before sockets are read, and immediates after.
      setTimeout(() => setImmediate(closeUnused), GRACE_MS);
    });
}
