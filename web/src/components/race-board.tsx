"use client";
import { useState, type ReactNode } from "react";
import type { Locale } from "@/i18n/config";
import { uiCopy } from "@/i18n/ui";
import { RatingChart, type ChartLine } from "./rating-chart";

/** Past this share of the season the whole axis is already full of lines, and one view is enough. */
const NEARLY_OVER = 0.85;
const LEGEND_ROW = 58;

/** Beside the legend the chart is as tall as it; on a phone it keeps a shape a thumb can scroll past. */
const chartHeight = (rows: number) => (width: number) => (width < 560 ? 300 : Math.max(340, rows * LEGEND_ROW));

/**
 * The season race: the chart and its ranked legend share one lit line. Pointing at a line in the
 * chart lights its legend row, pointing at or tabbing to a row lights its line, and the leader is
 * lit when nothing is pointed at. Rows arrive rendered by the server (names, leagues, links).
 * While the season runs the axis ends at now, so the lines get the width; the whole season,
 * with the time still to play, is one press away.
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
  const u = uiCopy(lang);
  const [active, setActive] = useState<string | null>(null);
  const [whole, setWhole] = useState(false);
  const lit = active ?? lines[0]?.id ?? null;
  const running = now !== null && now > from && (now - from) / (to - from) < NEARLY_OVER;
  return (
    <div className="cx-race">
      <div className="cx-race-plot">
        {running ? (
          <div className="cx-toggle" role="group" aria-label={u.range}>
            <button type="button" aria-pressed={!whole} onClick={() => setWhole(false)}>
              {u.rangeSoFar}
            </button>
            <button type="button" aria-pressed={whole} onClick={() => setWhole(true)}>
              {u.rangeWhole}
            </button>
          </div>
        ) : null}
        <RatingChart
          lines={lines}
          lang={lang}
          from={from}
          to={running && !whole ? now : to}
          now={now}
          active={lit}
          onActive={setActive}
          height={chartHeight(lines.length)}
          label={label}
        />
      </div>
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
