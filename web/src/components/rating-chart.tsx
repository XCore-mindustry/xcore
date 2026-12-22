"use client";
import { useEffect, useId, useMemo, useRef, useState, type KeyboardEvent, type PointerEvent } from "react";
import type { Locale } from "@/i18n/config";
import { communityCopy } from "@/i18n/community";
import { ratingCopy } from "@/i18n/rating";
import type { RatingPoint } from "@/lib/rating-series";
import {
  areaPath,
  moments,
  nearest,
  plotHeight,
  ratingAt,
  scales,
  stepPath,
  type Frame,
} from "@/lib/chart-geometry";

export type ChartLine = { id: string; name: string; points: RatingPoint[] };

/**
 * A rating-over-time chart in the card's accent.
 *
 * One line: the line, a 10% wash under it and its current rating at the end. Several lines: the
 * emphasis form, one line lit in the accent and the rest in Ghost Line as context, so ten lines
 * never need ten colours. The crosshair snaps to the nearest match; the tooltip lists every line
 * at that moment, highest first. Arrow keys move the crosshair, Up and Down pick a line.
 */
export function RatingChart({
  lines,
  lang,
  from,
  to,
  now = null,
  active = null,
  onActive,
  height: tall = 200,
  label,
}: {
  lines: ChartLine[];
  lang: Locale;
  from: number;
  to: number;
  /** A dashed "now" marker, drawn only when it falls inside the domain. */
  now?: number | null;
  /** The lit line; the first line when unset. */
  active?: string | null;
  onActive?: (id: string | null) => void;
  /** In pixels, or worked out from the width the chart was given. */
  height?: number | ((width: number) => number);
  label: string;
}) {
  const t = communityCopy(lang);
  const r = ratingCopy(lang);
  const box = useRef<HTMLDivElement>(null);
  const [width, setWidth] = useState(640);
  const [cursor, setCursor] = useState<number | null>(null);
  const [hovered, setHovered] = useState<string | null>(null);
  const tipId = useId();

  useEffect(() => {
    const node = box.current;
    if (!node) return;
    const observer = new ResizeObserver(([entry]) => {
      if (entry) setWidth(Math.max(240, Math.round(entry.contentRect.width)));
    });
    observer.observe(node);
    return () => observer.disconnect();
  }, []);

  const height = typeof tall === "function" ? tall(width) : tall;
  const single = lines.length === 1;
  const frame: Frame = { width, height, left: 48, right: single ? 56 : 20, top: 18, bottom: 28 };
  const points = useMemo(() => lines.map((line) => line.points), [lines]);
  const s = scales(frame, points, from, to);
  const snaps = useMemo(() => moments(points), [points]);
  const lit = hovered ?? active ?? lines[0]?.id ?? null;
  const litLine = lines.find((line) => line.id === lit) ?? lines[0];
  const floor = frame.top + plotHeight(frame);

  const day = new Intl.DateTimeFormat(lang, { day: "numeric", month: "short", timeZone: "UTC" });
  // UTC everywhere, as the axis and the table view are, so the three never disagree on a date.
  const moment = new Intl.DateTimeFormat(lang, { day: "numeric", month: "short", hour: "2-digit", minute: "2-digit", timeZone: "UTC" });
  const number = (value: number) => value.toLocaleString(lang);

  function pick(at: number, pointerY?: number) {
    const snapped = nearest(snaps, at);
    setCursor(snapped);
    if (snapped === null || pointerY === undefined || single) return;
    let best: string | null = null;
    let distance = Infinity;
    for (const line of lines) {
      const value = ratingAt(line.points, snapped);
      if (value === null) continue;
      const gap = Math.abs(s.y(value) - pointerY);
      if (gap < distance) {
        distance = gap;
        best = line.id;
      }
    }
    setHovered(best);
    onActive?.(best);
  }

  function move(event: PointerEvent<SVGSVGElement>) {
    const rect = event.currentTarget.getBoundingClientRect();
    const scale = width / Math.max(1, rect.width);
    pick(s.at((event.clientX - rect.left) * scale), (event.clientY - rect.top) * scale);
  }

  function lift(event: PointerEvent<SVGSVGElement>) {
    // A finger leaves the chart as it lifts; keep the readout until the next tap elsewhere (blur).
    if (event.pointerType !== "touch") leave();
  }

  function leave() {
    setCursor(null);
    setHovered(null);
    onActive?.(null);
  }

  function key(event: KeyboardEvent<SVGSVGElement>) {
    if (!snaps.length) return;
    const index = cursor === null ? snaps.length : snaps.indexOf(cursor);
    if (event.key === "ArrowLeft" || event.key === "ArrowRight") {
      event.preventDefault();
      const next = Math.min(snaps.length - 1, Math.max(0, index + (event.key === "ArrowLeft" ? -1 : 1)));
      setCursor(snaps[next] ?? null);
    } else if ((event.key === "ArrowUp" || event.key === "ArrowDown") && !single) {
      event.preventDefault();
      const at = lines.findIndex((line) => line.id === lit);
      const next = lines[(at + (event.key === "ArrowUp" ? lines.length - 1 : 1)) % lines.length];
      setHovered(next?.id ?? null);
      onActive?.(next?.id ?? null);
    } else if (event.key === "Escape") leave();
  }

  const readout =
    cursor === null
      ? []
      : lines
          .map((line) => ({ line, value: ratingAt(line.points, cursor) }))
          .filter((row): row is { line: ChartLine; value: number } => row.value !== null)
          .sort((a, b) => b.value - a.value);
  const cursorX = cursor === null ? 0 : s.x(cursor);
  const tipLeft = cursorX > width / 2;
  const nowX = now !== null && now > from && now < to ? s.x(now) : null;
  const end = litLine?.points.at(-1);
  const startLabel = day.format(from);
  const endLabel = day.format(to);

  return (
    <div className="cx-chart" ref={box}>
      <svg
        viewBox={`0 0 ${width} ${height}`}
        role="img"
        aria-label={label}
        aria-describedby={cursor !== null ? tipId : undefined}
        tabIndex={0}
        onPointerMove={move}
        onPointerDown={move}
        onPointerLeave={lift}
        onKeyDown={key}
        onBlur={leave}
      >
        {s.yTicks.map((tick) => (
          <g key={tick} className="cx-chart-grid">
            <line x1={frame.left} x2={width - frame.right} y1={s.y(tick)} y2={s.y(tick)} />
            <text x={frame.left - 8} y={s.y(tick)} dy="0.32em" textAnchor="end">
              {number(tick)}
            </text>
          </g>
        ))}
        <g className="cx-chart-axis">
          <text x={frame.left} y={height - 8}>
            {startLabel}
          </text>
          {endLabel !== startLabel ? (
            <text x={width - frame.right} y={height - 8} textAnchor="end">
              {endLabel}
            </text>
          ) : null}
        </g>
        {nowX !== null ? (
          <g className="cx-chart-now">
            <line x1={nowX} x2={nowX} y1={frame.top} y2={floor} />
            <text x={nowX} y={frame.top - 6} textAnchor="middle">
              {r.chartNow}
            </text>
          </g>
        ) : null}
        {single && litLine ? <path className="cx-chart-wash" d={areaPath(litLine.points, s, floor)} /> : null}
        {lines
          .filter((line) => line.id !== litLine?.id)
          .map((line) => (
            <path key={line.id} className="cx-chart-line" data-context="" d={stepPath(line.points, s)} />
          ))}
        {litLine ? (
          <path className="cx-chart-line" data-draw={single || undefined} pathLength={1} d={stepPath(litLine.points, s)} />
        ) : null}
        {end ? (
          <g className="cx-chart-end">
            <circle cx={s.x(end.at)} cy={s.y(end.rating)} r={4} />
            {single ? (
              <text x={s.x(end.at) + 10} y={s.y(end.rating)} dy="0.32em">
                {number(end.rating)}
              </text>
            ) : null}
          </g>
        ) : null}
        {cursor !== null ? (
          <line className="cx-chart-cross" x1={cursorX} x2={cursorX} y1={frame.top} y2={floor} />
        ) : null}
      </svg>
      {cursor !== null && readout.length ? (
        <div
          id={tipId}
          className="cx-chart-tip"
          role="status"
          style={{ left: `${(cursorX / width) * 100}%`, transform: tipLeft ? "translateX(calc(-100% - 12px))" : "translateX(12px)" }}
        >
          <p className="cx-chart-tip-when">{moment.format(cursor)} UTC</p>
          <ul>
            {readout.map(({ line, value }) => (
              <li key={line.id} data-lit={line.id === litLine?.id || undefined}>
                <span className="cx-chart-key" aria-hidden />
                <strong>{number(value)}</strong>
                {single ? <span>{t.rating}</span> : <span>{line.name}</span>}
              </li>
            ))}
          </ul>
        </div>
      ) : null}
    </div>
  );
}
