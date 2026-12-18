/**
 * Geometry for the rating charts: scales, step paths and lookups. Pure, so the server and the
 * browser draw the same picture and the math is tested without a DOM.
 *
 * Ratings change only when a match ends, so lines are drawn as steps (flat until the next match),
 * never as slopes that would invent ratings between matches.
 */
import { niceTicks, ratingExtent, type RatingPoint } from "./rating-series";

export type Frame = {
  width: number;
  height: number;
  left: number;
  right: number;
  top: number;
  bottom: number;
};

export type Scales = {
  x: (at: number) => number;
  y: (rating: number) => number;
  /** The time under a horizontal pixel position, clamped to the domain. */
  at: (px: number) => number;
  yTicks: number[];
  from: number;
  to: number;
};

export function plotWidth(frame: Frame): number {
  return Math.max(1, frame.width - frame.left - frame.right);
}

export function plotHeight(frame: Frame): number {
  return Math.max(1, frame.height - frame.top - frame.bottom);
}

export function scales(frame: Frame, series: readonly (readonly RatingPoint[])[], from: number, to: number): Scales {
  const extent = ratingExtent(series) ?? [1000, 1000];
  const yTicks = niceTicks(extent[0], extent[1], 4);
  const low = yTicks[0] ?? extent[0];
  const high = yTicks.at(-1) ?? extent[1];
  const span = Math.max(1, to - from);
  const width = plotWidth(frame);
  const height = plotHeight(frame);
  return {
    x: (at) => frame.left + ((at - from) / span) * width,
    y: (rating) => frame.top + (1 - (rating - low) / Math.max(1, high - low)) * height,
    at: (px) => from + Math.min(1, Math.max(0, (px - frame.left) / width)) * span,
    yTicks,
    from,
    to,
  };
}

const round = (value: number) => Math.round(value * 10) / 10;

/** An SVG path that holds each rating flat until the next point. */
export function stepPath(points: readonly RatingPoint[], s: Pick<Scales, "x" | "y">): string {
  const first = points[0];
  if (!first) return "";
  let d = `M${round(s.x(first.at))} ${round(s.y(first.rating))}`;
  for (const point of points.slice(1)) d += `H${round(s.x(point.at))}V${round(s.y(point.rating))}`;
  return d;
}

/** The step path closed down to the plot's floor, for the single-line wash. */
export function areaPath(points: readonly RatingPoint[], s: Pick<Scales, "x" | "y">, floor: number): string {
  const line = stepPath(points, s);
  const first = points[0];
  const last = points.at(-1);
  if (!line || !first || !last) return "";
  return `${line}V${round(floor)}H${round(s.x(first.at))}Z`;
}

/** The index of the last point at or before `at`, or -1 before the line starts. */
export function indexAt(points: readonly RatingPoint[], at: number): number {
  let low = 0;
  let high = points.length - 1;
  let found = -1;
  while (low <= high) {
    const mid = (low + high) >> 1;
    if (points[mid]!.at <= at) {
      found = mid;
      low = mid + 1;
    } else high = mid - 1;
  }
  return found;
}

/** A line's rating at a moment, or null before its first point or after its last. */
export function ratingAt(points: readonly RatingPoint[], at: number): number | null {
  const last = points.at(-1);
  if (!last || at > last.at) return null;
  const index = indexAt(points, at);
  return index < 0 ? null : points[index]!.rating;
}

/** Every distinct moment any line changes, sorted: the positions the crosshair snaps to. */
export function moments(series: readonly (readonly RatingPoint[])[]): number[] {
  return [...new Set(series.flatMap((line) => line.map((point) => point.at)))].sort((a, b) => a - b);
}

/** The value in a sorted list nearest to `at`. */
export function nearest(sorted: readonly number[], at: number): number | null {
  if (!sorted.length) return null;
  let low = 0;
  let high = sorted.length - 1;
  while (high - low > 1) {
    const mid = (low + high) >> 1;
    if (sorted[mid]! <= at) low = mid;
    else high = mid;
  }
  return Math.abs(sorted[low]! - at) <= Math.abs(sorted[high]! - at) ? sorted[low]! : sorted[high]!;
}
