"use client";
import { useCallback, useEffect, useRef, useState } from "react";
import { afterRequest, firstView, type LiveServers, NewestList } from "@/lib/live-servers";

/** A lost connection may never report itself. Longer than a round, so a slow network still gets its list. */
const TIMEOUT_MS = 30_000;

/** Outlives the page: a visitor who comes back by Back gets a new one. */
const newest = new NewestList();

/** The server list the page came with, and `refresh` to ask for the current one. */
export function useLiveServers(initial: LiveServers | null) {
  const [view, setView] = useState(() => firstView(initial));
  const turns = useRef(0);
  // Coming back to this page by a link keeps the state but brings a newer list.
  if (view.initial !== initial) setView(firstView(initial));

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
    if (live) newest.add(live);
    setView((current) => afterRequest(current, initial, turn, live));
  }, [initial]);

  // Also runs when a kept page is shown again.
  useEffect(() => {
    if (!newest.add(initial)) void refresh();
  }, [initial, refresh]);

  return { live: view.live, stale: view.stale, refresh };
}
