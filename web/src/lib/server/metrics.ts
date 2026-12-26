import "server-only";
import { subscribe } from "node:diagnostics_channel";
import { createServer, type IncomingMessage, type Server, type ServerResponse } from "node:http";
import { collectDefaultMetrics, Counter, Gauge, Histogram, Registry } from "prom-client";
import { hasLocale } from "@/i18n/config";
import { getWebDb } from "./db";

/** Every page under /{lang}; "other" is any address that is not a page. */
export const PAGES = [
  "home", "apply", "link", "match", "matches", "me", "player", "players", "season", "servers", "top", "other",
] as const;
export const HANDLERS = [
  "/api/accounts/confirm", "/api/applications", "/api/auth/discord", "/api/auth/discord/callback",
  "/api/auth/logout", "/api/players", "/api/servers", "/discord/link",
] as const;

/** Label values come from the lists above, never from the address itself: anyone can request any address. */
export function pageOf(pathname: string): (typeof PAGES)[number] {
  const [, lang, section, id, rest] = pathname.split("/");
  if (!hasLocale(lang ?? "") || rest) return "other";
  if (!section) return "home";
  if (id) return section === "players" ? "player" : section === "matches" ? "match" : "other";
  if (["home", "player", "match"].includes(section)) return "other";
  return PAGES.find((page) => page === section) ?? "other";
}

export function routeOf(url: string, headers: NodeJS.Dict<string | string[]>): string {
  const pathname = url.split("?")[0];
  if (pathname.startsWith("/_next/") || /\.[a-z0-9]+$/.test(pathname)) return "static";
  // Links fetch their target ahead of a click; those must not count as page loads.
  if (headers["next-router-prefetch"] || headers["next-router-segment-prefetch"]) return "prefetch";
  return HANDLERS.find((route) => route === pathname) ?? pageOf(pathname);
}

function createMetrics() {
  const registry = new Registry();
  const registers = [registry];
  collectDefaultMetrics({ register: registry });
  const metrics = {
    registry,
    signIns: new Counter({
      name: "xcore_web_sign_ins_total",
      help: "Finished Discord sign-ins",
      labelNames: ["result"],
      registers,
    }),
    errors: new Counter({
      name: "xcore_web_errors_total",
      help: "Errors that the code did not catch, while rendering a page or handling a request",
      labelNames: ["route"],
      registers,
    }),
    requests: new Histogram({
      name: "xcore_web_http_request_duration_seconds",
      help: "Time until the whole response was sent",
      labelNames: ["route", "code"],
      buckets: [0.025, 0.05, 0.1, 0.25, 0.5, 1, 2.5, 5],
      registers,
    }),
    mongoUp: new Gauge({
      name: "xcore_web_mongo_up",
      help: "Whether the website can query its database",
      registers,
    }),
  };
  // rate() and increase() miss the first event of a series that did not exist before it.
  for (const result of ["ok", "cancelled", "failed"]) metrics.signIns.inc({ result }, 0);
  for (const route of [...PAGES, ...HANDLERS, "static", "prefetch"]) {
    metrics.errors.inc({ route }, 0);
    for (const code of ["2xx", "3xx", "4xx", "5xx"]) metrics.requests.zero({ route, code });
  }
  return metrics;
}

// Next bundles instrumentation.ts and the route handlers separately, so a module variable would exist twice.
const shared = globalThis as { xcoreWebMetrics?: ReturnType<typeof createMetrics> };
export const metrics = (shared.xcoreWebMetrics ??= createMetrics());

/** Asked on every scrape, so the gauge is never older than the scrape. */
async function checkMongo() {
  try {
    await (await getWebDb()).command({ ping: 1 });
    metrics.mongoUp.set(1);
  } catch {
    metrics.mongoUp.set(0);
  }
}

type HttpMessage = { request: IncomingMessage; response: ServerResponse; server: Server };

/** Times every request of this process except the scrapes themselves. */
function observeRequests(scrapes: Server) {
  const started = new WeakMap<IncomingMessage, { route: string; at: number }>();
  subscribe("http.server.request.start", (message) => {
    const { request, server } = message as HttpMessage;
    // Read now: Next rewrites the URL of a request while it handles it.
    if (server !== scrapes) started.set(request, { route: routeOf(request.url ?? "", request.headers), at: performance.now() });
  });
  subscribe("http.server.response.finish", (message) => {
    const { request, response } = message as HttpMessage;
    const start = started.get(request);
    if (start)
      metrics.requests.observe(
        { route: start.route, code: `${Math.floor(response.statusCode / 100)}xx` },
        (performance.now() - start.at) / 1_000,
      );
  });
}

/** A port of its own, because Caddy publishes every path of the website's port. */
export function serveMetrics(port: number) {
  const server = createServer(async (_request, response) => {
    await checkMongo();
    response.setHeader("Content-Type", metrics.registry.contentType);
    response.end(await metrics.registry.metrics());
  });
  // Without a listener a busy port would take the website down.
  server.on("error", (error) => console.error("Metrics are not served:", error.message));
  server.listen(port, process.env.HOSTNAME);
  observeRequests(server);
}
