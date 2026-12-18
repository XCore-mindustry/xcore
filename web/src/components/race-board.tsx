"use client";
import { useState, type ReactNode } from "react";
import type { Locale } from "@/i18n/config";
import { RatingChart, type ChartLine } from "./rating-chart";

/**
 * The season race: the chart and its ranked legend share one lit line. Pointing at a line in the
 * chart lights its legend row, pointing at or tabbing to a row lights its line, and the leader is
 * lit when nothing is pointed at. Rows arrive rendered by the server (names, leagues, links).
 */
export function RaceBoard({
  lines,
  rows,
  lang,
  from,
  to,
  now,
  label,
  legendLabel,
}: {
  lines: ChartLine[];
  rows: ReactNode[];
  lang: Locale;
  from: number;
  to: number;
  now: number | null;
  label: string;
  legendLabel: string;
}) {
  const [active, setActive] = useState<string | null>(null);
  const lit = active ?? lines[0]?.id ?? null;
  return (
    <div className="cx-race">
      <RatingChart
        lines={lines}
        lang={lang}
        from={from}
        to={to}
        now={now}
        active={lit}
        onActive={setActive}
        height={340}
        label={label}
      />
      <ol className="cx-race-legend" aria-label={legendLabel}>
        {lines.map((line, index) => (
          <li
            key={line.id}
            data-lit={line.id === lit || undefined}
            onPointerEnter={() => setActive(line.id)}
            onPointerLeave={() => setActive(null)}
            onFocus={() => setActive(line.id)}
            onBlur={() => setActive(null)}
          >
            <span className="cx-chart-key" aria-hidden />
            {rows[index]}
          </li>
        ))}
      </ol>
    </div>
  );
}
