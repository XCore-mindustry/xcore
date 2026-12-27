import { afterAll, expect, test } from "bun:test";
import { mkdtemp, rm } from "node:fs/promises";
import { connect, type Socket } from "node:net";
import { tmpdir } from "node:os";
import { join } from "node:path";

const dir = await mkdtemp(join(tmpdir(), "xcore-web-shutdown-"));
afterAll(() => rm(dir, { recursive: true }));

// A server that stops the way Next's does: its listener is there first and waits for close().
// It runs in Node like the website, because Bun has no net.server.socket channel.
await Bun.write(join(dir, "server.ts"), `
  import { createServer } from "node:http";
  import { register } from ${JSON.stringify(join(import.meta.dir, "../src/instrumentation.ts"))};
  const server = createServer((request, response) => {
    if (request.url !== "/slow") return response.end("quick");
    response.write("first ");
    setTimeout(() => response.end("last"), 1_200);
  });
  for (const [signal, code] of [["SIGTERM", 143], ["SIGINT", 130]] as const)
    process.on(signal, () => server.close(() => process.exit(code)));
  server.listen(0, "127.0.0.1", async () => {
    await register();
    console.log((server.address() as { port: number }).port);
  });
`);
const built = await Bun.build({
  entrypoints: [join(dir, "server.ts")],
  outdir: dir,
  target: "node",
  naming: "server.mjs",
  define: { "process.env.NODE_ENV": '"production"' },
  plugins: [{
    name: "only-what-the-stop-needs",
    setup: (build) => {
      build.onResolve({ filter: /^server-only$|\/metrics$/ }, ({ path }) => ({ path, namespace: "empty" }));
      build.onLoad({ filter: /.*/, namespace: "empty" }, () => ({ contents: "export {}" }));
    },
  }],
});
if (!built.success) throw new AggregateError(built.logs);

async function startServer() {
  const child = Bun.spawn(["node", join(dir, "server.mjs")], {
    env: { PATH: process.env.PATH, NEXT_RUNTIME: "nodejs" },
    stdout: "pipe",
  });
  const { value } = await child.stdout.getReader().read();
  const port = Number(new TextDecoder().decode(value));
  const open = () => new Promise<{ socket: Socket; closed: Promise<string> }>((resolve, reject) => {
    let received = "";
    const socket = connect(port, "127.0.0.1", () => resolve({ socket, closed }));
    socket.on("data", (data) => (received += data)).on("error", reject);
    const closed = new Promise<string>((done) => socket.on("close", () => done(received)));
  });
  const exitWithin = (ms: number) => Promise.race([child.exited, Bun.sleep(ms).then(() => "still running")]);
  return { child, open, exitWithin };
}
const request = (path: string) => `GET ${path} HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n`;

for (const [signal, code] of [["SIGTERM", 143], ["SIGINT", 130]] as const)
  test(`connections that never sent a request do not hold up ${signal}`, async () => {
    const { child, open, exitWithin } = await startServer();
    try {
      await Promise.all([open(), open(), open()]);
      await Bun.sleep(100);
      child.kill(signal);
      expect(await exitWithin(3_000)).toBe(code);
    } finally {
      child.kill("SIGKILL");
    }
  });

test("requests that are under way or just arriving are still answered in full", async () => {
  const { child, open, exitWithin } = await startServer();
  try {
    const [slow, half, late] = await Promise.all([open(), open(), open()]);
    slow.socket.write(request("/slow"));
    half.socket.write(request("/half").slice(0, 20));
    await Bun.sleep(100);
    child.kill("SIGTERM");
    await Bun.sleep(100);
    late.socket.write(request("/late"));
    expect(await late.closed).toEndWith("quick");
    expect(await slow.closed).toContain("last");
    half.socket.write(request("/half").slice(20));
    expect(await half.closed).toEndWith("quick");
    expect(await exitWithin(3_000)).toBe(143);
  } finally {
    child.kill("SIGKILL");
  }
});

test("a connection that was busy at the stop is closed after its next answer", async () => {
  const { child, open, exitWithin } = await startServer();
  try {
    const { socket, closed } = await open();
    socket.write(request("/slow").replace("Connection: close\r\n", ""));
    await Bun.sleep(100);
    child.kill("SIGTERM");
    await Bun.sleep(1_500);
    socket.write(request("/next").replace("Connection: close\r\n", ""));
    const answers = await Promise.race([closed, Bun.sleep(2_000).then(() => "still open")]);
    expect(answers).toMatch(/last[^]*Connection: close[^]*quick$/);
    expect(await exitWithin(1_000)).toBe(143);
  } finally {
    child.kill("SIGKILL");
  }
});
