"use client";
import { useEffect, useState, useTransition } from "react";
import { useRouter } from "next/navigation";
import type { Locale } from "@/i18n/config";
import { uiCopy } from "@/i18n/ui";
import { glyph } from "@/content";
import { Glyph } from "./kit";

/**
 * Re-renders the page's server components on an interval while the tab is visible, and once when
 * it becomes visible again, so a live list never shows a stale minute without a reload. The strip
 * shows the wait running down and lets an impatient visitor skip it.
 */
export function LiveRefresh({ lang, seconds = 15 }: { lang: Locale; seconds?: number }) {
  const u = uiCopy(lang);
  const router = useRouter();
  const [pending, start] = useTransition();
  // Each round restarts the wait, whether the timer, the button or a returning tab began it.
  const [round, setRound] = useState(0);

  useEffect(() => {
    const refresh = () => {
      if (document.visibilityState !== "visible") return;
      setRound((n) => n + 1);
      start(() => router.refresh());
    };
    const timer = window.setTimeout(refresh, seconds * 1000);
    document.addEventListener("visibilitychange", refresh);
    return () => {
      window.clearTimeout(timer);
      document.removeEventListener("visibilitychange", refresh);
    };
  }, [router, seconds, round]);

  return (
    <div className="cx-live">
      <span className="cx-live-note">
        <span className="cx-dot" aria-hidden />
        {u.liveNote}
      </span>
      <button
        type="button"
        className="cx-live-now"
        aria-busy={pending}
        onClick={() => {
          setRound((n) => n + 1);
          start(() => router.refresh());
        }}
      >
        <Glyph c={glyph.refresh} />
        {u.liveNow}
      </button>
      <span key={round} className="cx-live-wait" style={{ animationDuration: `${seconds}s` }} aria-hidden />
    </div>
  );
}
