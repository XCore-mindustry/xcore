"use client";
import { useCallback, useRef, useState } from "react";
import { afterRequest, type LiveServers, type ServersView } from "@/lib/live-servers";

/** A lost connection may never report itself. Longer than a round, so a slow network still gets its list. */
const TIMEOUT_MS = 30_000;

/** The server list the page came with, and `refresh` to ask for the current one. */
export function useLiveServers(initial: LiveServers | null) {
  const [from, setFrom] = useState(initial);
  const [view, setView] = useState<ServersView>({ live: initial, stale: false, turn: 0 });
  const turns = useRef(0);
  // Coming back to this page by a link keeps the state but brings a newer list.
  if (from !== initial) {
    setFrom(initial);
    setView({ live: initial, stale: false, turn: view.turn });
  }

  const refresh = useCallback(async () => {
    const turn = ++turns.current;
    let live: LiveServers | null | undefined;
    try {
      const response = await fetch("/api/servers", { signal: AbortSignal.timeout(TIMEOUT_MS) });
      if (response.ok) live = (await response.json()) as LiveServers;
      else if (response.status === 503) live = null;
      // The site was rolled back to a version without this address: load the page that fits it.
      else if (response.status === 404) window.location.reload();
    } catch {
      /* No answer: the last list stays, marked, and the next round tries again. */
    }
    setView((current) => afterRequest(current, turn, live));
  }, []);

  return { live: view.live, stale: view.stale, refresh };
}
