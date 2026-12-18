/**
 * Rating-over-time series, built from the rated matches a player already has.
 *
 * Every counted participant row of `rating_matches` carries the rating before and after
 * the match, so a series is: the rating before the first match, then the rating after each
 * match in time order. Ratings can also move outside matches (an admin correction, a merge),
 * so the standing's current rating closes the series when it differs from the last match.
 *
 * Pure and framework-free: the server readers feed it rows, the chart draws what it returns.
 */

export type RatingPoint = {
  /** Epoch milliseconds. */
  at: number;
  rating: number;
};

export type RatedMatchRow = {
  /** When the match ended, epoch milliseconds. */
  endedAt: number;
  before: number;
  after: number;
};

/** The most points a chart draws per line; more only adds ink a reader cannot separate. */
export const MAX_SERIES_POINTS = 160;

/** Builds a series from match rows in any order and the standing's current rating. */
export function buildRatingSeries(
  rows: readonly RatedMatchRow[],
  current?: { rating: number; at: number } | null,
): RatingPoint[] {
  const ordered = rows
    .filter((row) => Number.isFinite(row.endedAt) && Number.isFinite(row.before) && Number.isFinite(row.after))
    .toSorted((a, b) => a.endedAt - b.endedAt);
  const points: RatingPoint[] = [];
  const first = ordered[0];
  if (first) {
    // The starting rating sits just before the first match, so the first step shows as a step.
    points.push({ at: first.endedAt - 1, rating: first.before });
    for (const row of ordered) points.push({ at: row.endedAt, rating: row.after });
  }
  if (current && Number.isFinite(current.rating)) {
    const last = points.at(-1);
    // The line runs to `current.at` even when the rating has not moved since the last match, so a
    // leader who stopped playing still has a value wherever the race chart reads it.
    if (!last) points.push({ at: current.at, rating: current.rating });
    else if (last.rating !== current.rating) points.push({ at: Math.max(current.at, last.at + 1), rating: current.rating });
    else if (current.at > last.at) points.push({ at: current.at, rating: current.rating });
  }
  return points;
}

/**
 * Thins a series to at most `max` points, evenly by position, while keeping the first point,
 * the last point and the peak: those are the three a player reads off the line.
 */
export function downsample(points: readonly RatingPoint[], max = MAX_SERIES_POINTS): RatingPoint[] {
  if (points.length <= max || max < 3) return points.slice();
  let peak = 0;
  for (let i = 1; i < points.length; i++) if (points[i]!.rating > points[peak]!.rating) peak = i;
  const keep = new Set<number>([0, points.length - 1, peak]);
  // An even grid of max - 2 steps from the first index to the last; it may hold fewer than max points.
  const step = (points.length - 1) / (max - 2);
  for (let i = 0; keep.size < max && i <= max - 2; i++) keep.add(Math.min(points.length - 1, Math.round(i * step)));
  return [...keep].toSorted((a, b) => a - b).map((i) => points[i]!);
}

/** The rating extremes of a set of series, or null when nothing has points. */
export function ratingExtent(series: readonly (readonly RatingPoint[])[]): [number, number] | null {
  let min = Infinity;
  let max = -Infinity;
  for (const line of series)
    for (const point of line) {
      if (point.rating < min) min = point.rating;
      if (point.rating > max) max = point.rating;
    }
  return min <= max ? [min, max] : null;
}

/** Round tick values covering [min, max], about `count` of them, on a 1-2-5 step. */
export function niceTicks(min: number, max: number, count = 4): number[] {
  if (!Number.isFinite(min) || !Number.isFinite(max)) return [];
  if (min === max) {
    min -= 50;
    max += 50;
  }
  const raw = (max - min) / Math.max(1, count);
  const magnitude = 10 ** Math.floor(Math.log10(raw));
  // Ratings are whole numbers, so a step under 1 would only repeat ticks after rounding.
  const step = Math.max(1, ([1, 2, 5, 10].find((m) => m * magnitude >= raw) ?? 10) * magnitude);
  const first = Math.floor(min / step);
  const last = Math.ceil(max / step);
  return Array.from({ length: last - first + 1 }, (_, i) => Math.round((first + i) * step));
}
