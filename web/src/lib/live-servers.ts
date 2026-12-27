import type { LiveServer } from "@/lib/server/servers";

/**
 * What /api/servers answers, shared by the route and the page that keeps it current. A tab opened
 * before a deploy goes on reading it afterwards, so fields may be added but not renamed or removed.
 */
export type LiveServers = { servers: LiveServer[]; now: number };

/**
 * What the page shows: the list, or null when the site cannot read it. `stale` means the last
 * request got no answer; `turn` is the newest request that has been answered; `initial` is the
 * list the page came with.
 */
export type ServersView = { live: LiveServers | null; stale: boolean; turn: number; initial: LiveServers | null };

export const firstView = (initial: LiveServers | null): ServersView => ({ live: initial, stale: false, turn: 0, initial });

/**
 * The view after request number `turn` ended with a list, with null, or without an answer (undefined).
 * `initial` is what the page had come with when the request was made.
 */
export function afterRequest(
  view: ServersView,
  initial: LiveServers | null,
  turn: number,
  live: LiveServers | null | undefined,
): ServersView {
  // A slow answer that a newer one, or a newer page, has overtaken.
  if (initial !== view.initial || turn < view.turn) return view;
  return live === undefined ? { ...view, stale: true, turn } : { ...view, live, stale: false, turn };
}

/** Remembers the newest list of this tab. Back can bring a page with the list of its first load. */
export class NewestList {
  private now = -Infinity;

  /** Takes note of a list, and tells whether it is one this tab has not had before. */
  add(live: LiveServers | null) {
    if (!live || live.now <= this.now) return false;
    this.now = live.now;
    return true;
  }
}
