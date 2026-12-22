"use client";
import { useEffect, useState } from "react";
import { glyph } from "@/content";
import { Glyph } from "./kit";

/** A piece of machine text that copies itself when pressed and says so in place. */
export function CopyChip({
  value,
  label,
  copied,
  failed,
  children,
}: {
  value: string;
  /** What pressing it does, for assistive technology. */
  label: string;
  copied: string;
  failed: string;
  children: string;
}) {
  const [state, setState] = useState<"idle" | "ok" | "fail">("idle");

  useEffect(() => {
    if (state === "idle") return;
    const timer = window.setTimeout(() => setState("idle"), 1_600);
    return () => window.clearTimeout(timer);
  }, [state]);

  return (
    <button
      type="button"
      className="cx-copy"
      data-state={state}
      aria-label={`${children}. ${label}`}
      onClick={async () => {
        try {
          await navigator.clipboard.writeText(value);
          setState("ok");
        } catch {
          setState("fail");
        }
      }}
    >
      <span className="cx-copy-text">{children}</span>
      <Glyph c={state === "ok" ? glyph.ok : state === "fail" ? glyph.warning : glyph.copy} />
      <span role="status" className="cx-copy-said">
        {state === "ok" ? copied : state === "fail" ? failed : ""}
      </span>
    </button>
  );
}
