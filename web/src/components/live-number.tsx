"use client";
import { useEffect, useRef, useState } from "react";
import type { Locale } from "@/i18n/config";
import { ratingCopy } from "@/i18n/rating";

const RUN_MS = 600;

/** A number that runs to its new value when the page refreshes, and shows by how much it moved. */
export function LiveNumber({ value, lang }: { value: number; lang: Locale }) {
  const node = useRef<HTMLSpanElement>(null);
  const [last, setLast] = useState(value);
  const [change, setChange] = useState({ from: value, by: 0, at: 0 });
  if (value !== last) {
    setLast(value);
    setChange({ from: last, by: value - last, at: change.at + 1 });
  }

  useEffect(() => {
    const target = node.current;
    if (!target || !change.by || window.matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    let frame = 0;
    const started = performance.now();
    const run = (time: number) => {
      const part = Math.min(1, Math.max(0, (time - started) / RUN_MS));
      target.textContent = Math.round(change.from + change.by * (1 - (1 - part) ** 3)).toLocaleString(lang);
      if (part < 1) frame = requestAnimationFrame(run);
    };
    run(started);
    return () => {
      cancelAnimationFrame(frame);
      target.textContent = (change.from + change.by).toLocaleString(lang);
    };
  }, [change, lang]);

  return (
    <span className="cx-live-num">
      {/* The run writes the text itself, so React must not own a child it would try to patch. */}
      <span ref={node} key={value}>
        {value.toLocaleString(lang)}
      </span>
      {change.by ? (
        // Its sibling's key is a bare number too: two equal keys make React throw and lose the page.
        <span key={`change-${change.at}`} className="cx-live-change" data-sign={Math.sign(change.by)} aria-hidden>
          {change.by > 0 ? "+" : "−"}
          {Math.abs(change.by).toLocaleString(lang)}
        </span>
      ) : null}
    </span>
  );
}

/** "heard 12 s ago", counting on between refreshes. `age` is what the server measured. */
export function HeardAgo({ age, lang }: { age: number; lang: Locale }) {
  const [clock, setClock] = useState({ age, passed: 0 });
  if (clock.age !== age) setClock({ age, passed: 0 });
  useEffect(() => {
    const started = Date.now();
    const timer = window.setInterval(
      () => setClock({ age, passed: Math.floor((Date.now() - started) / 1000) }),
      1_000,
    );
    return () => window.clearInterval(timer);
  }, [age]);
  return <span>{ratingCopy(lang).heard(age + clock.passed)}</span>;
}
