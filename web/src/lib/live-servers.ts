import type { LiveServer } from "@/lib/server/servers";

/**
 * What /api/servers answers, shared by the route and the page that keeps it current. A tab opened
 * before a deploy goes on reading it afterwards, so fields may be added but not renamed or removed.
 */
export type LiveServers = { servers: LiveServer[]; now: number };

/**
 * What the page shows: the list, or null when the site cannot read it. `stale` means the last
 * request got no answer; `turn` is the newest request that has been answered.
 */
export type ServersView = { live: LiveServers | null; stale: boolean; turn: number };

/** The view after request number `turn` ended with a list, with null, or without an answer (undefined). */
export function afterRequest(view: ServersView, turn: number, live: LiveServers | null | undefined): ServersView {
  // A slow answer that a newer one has overtaken.
  if (turn < view.turn) return view;
  return live === undefined ? { ...view, stale: true, turn } : { live, stale: false, turn };
}
