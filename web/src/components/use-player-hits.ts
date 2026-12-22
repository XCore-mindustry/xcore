"use client";
import { useEffect, useState } from "react";
import { worthSearching, type PlayerHits } from "@/lib/player-hits";

type Answer = PlayerHits & { query: string; failed: boolean };

const DEBOUNCE_MS = 160;

/**
 * Players matching what is being typed. The last answer stays until the next one arrives, so the
 * list never blinks between keystrokes; `pending` says it is for an older query.
 */
export function usePlayerHits(text: string): { answer: Answer | null; pending: boolean } {
  const query = text.trim();
  const active = worthSearching(query);
  const [answer, setAnswer] = useState<Answer | null>(null);

  useEffect(() => {
    if (!active) return;
    const request = new AbortController();
    const timer = window.setTimeout(async () => {
      try {
        const response = await fetch(`/api/players?q=${encodeURIComponent(query)}`, { signal: request.signal });
        if (!response.ok) throw new Error(String(response.status));
        const hits = (await response.json()) as PlayerHits;
        if (!request.signal.aborted) setAnswer({ ...hits, query, failed: false });
      } catch {
        if (!request.signal.aborted) setAnswer({ items: [], total: 0, query, failed: true });
      }
    }, DEBOUNCE_MS);
    return () => {
      window.clearTimeout(timer);
      request.abort();
    };
  }, [query, active]);

  return active ? { answer, pending: answer?.query !== query } : { answer: null, pending: false };
}
