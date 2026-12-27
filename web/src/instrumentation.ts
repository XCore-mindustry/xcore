import type { Instrumentation } from "next";

export async function register() {
  // Not in development: there Next closes every connection itself.
  if (process.env.NEXT_RUNTIME === "nodejs" && process.env.NODE_ENV === "production") {
    const { finishConnectionsOnStop } = await import("./lib/server/shutdown");
    finishConnectionsOnStop();
  }
  if (process.env.NEXT_RUNTIME === "nodejs" && process.env.METRICS_PORT) {
    const { serveMetrics } = await import("./lib/server/metrics");
    serveMetrics(Number(process.env.METRICS_PORT));
  }
}

export const onRequestError: Instrumentation.onRequestError = async (_error, request) => {
  if (process.env.NEXT_RUNTIME === "nodejs") {
    const { metrics, routeOf } = await import("./lib/server/metrics");
    metrics.errors.inc({ route: routeOf(request.path, request.headers) });
  }
};
