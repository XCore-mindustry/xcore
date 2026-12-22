"use client";
import { useLinkStatus } from "next/link";
import { ViewTransition } from "react";

/** The kit's pressed-tab line. Drawn in the current item of a set, it slides there from the last one. */
export function TabMark({ set }: { set: string }) {
  return (
    <ViewTransition name={`tab-mark-${set}`} share="tab-mark" default="none">
      <span className="cx-tab-mark" aria-hidden />
    </ViewTransition>
  );
}

/** Inside a link: a running line while its page is on the way. Fast answers never show it. */
export function LinkWait() {
  const { pending } = useLinkStatus();
  return <span className="cx-wait" data-on={pending || undefined} aria-hidden />;
}
