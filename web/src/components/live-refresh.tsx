"use client";
import { useCallback, useEffect, useState } from "react";
import type { Locale } from "@/i18n/config";
import { uiCopy } from "@/i18n/ui";
import { glyph } from "@/content";
import { Glyph } from "./kit";

/**
 * Calls `refresh` on an interval while the tab is visible, and once when it becomes visible again,
 * so a live list never shows a stale minute without a reload. The strip shows the wait running
 * down and lets an impatient visitor skip it.
 */
export function LiveRefresh({
  lang,
  refresh,
  seconds = 15,
}: {
  lang: Locale;
  refresh: () => Promise<void>;
  seconds?: number;
}) {
  const u = uiCopy(lang);
  // Each round restarts the wait, whether the timer, the button or a returning tab began it.
  const [round, setRound] = useState(0);
  // Not a transition: React holds back link clicks until an async transition ends.
  const [running, setRunning] = useState(0);
  const run = useCallback(() => {
    setRound((n) => n + 1);
    setRunning((n) => n + 1);
    void refresh().finally(() => setRunning((n) => n - 1));
  }, [refresh]);

  useEffect(() => {
    const runIfVisible = () => {
      if (document.visibilityState === "visible") run();
    };
    const timer = window.setTimeout(runIfVisible, seconds * 1000);
    document.addEventListener("visibilitychange", runIfVisible);
    return () => {
      window.clearTimeout(timer);
      document.removeEventListener("visibilitychange", runIfVisible);
    };
  }, [run, seconds, round]);

  return (
    <div className="cx-live">
      <span className="cx-live-note">
        <span className="cx-dot" aria-hidden />
        {u.liveNote}
      </span>
      <button
        type="button"
        className="cx-live-now"
        aria-busy={running > 0}
        onClick={run}
      >
        <Glyph c={glyph.refresh} />
        {u.liveNow}
      </button>
      <span key={round} className="cx-live-wait" style={{ animationDuration: `${seconds}s` }} aria-hidden />
    </div>
  );
}
