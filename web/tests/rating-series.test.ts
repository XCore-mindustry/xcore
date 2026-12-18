import { describe, expect, it } from "bun:test";
import { buildRatingSeries, downsample, niceTicks, ratingExtent, type RatingPoint } from "../src/lib/rating-series";
import { areaPath, moments, nearest, ratingAt, scales, stepPath } from "../src/lib/chart-geometry";
import { plainGameText } from "../src/lib/game-text";
import { serverMode } from "../src/lib/server-mode";

describe("buildRatingSeries", () => {
  it("starts at the rating before the first match and follows every match in time order", () => {
    const series = buildRatingSeries([
      { endedAt: 3_000, before: 1016, after: 1030 },
      { endedAt: 1_000, before: 1000, after: 1016 },
    ]);
    expect(series).toEqual([
      { at: 999, rating: 1000 },
      { at: 1_000, rating: 1016 },
      { at: 3_000, rating: 1030 },
    ]);
  });

  it("closes with the standing's rating when it moved outside matches", () => {
    const series = buildRatingSeries([{ endedAt: 1_000, before: 1000, after: 1016 }], { rating: 1050, at: 9_000 });
    expect(series.at(-1)).toEqual({ at: 9_000, rating: 1050 });
  });

  it("runs an unchanged rating on to the line's end, so a leader who stopped playing still reads", () => {
    const series = buildRatingSeries([{ endedAt: 1_000, before: 1000, after: 1016 }], { rating: 1016, at: 9_000 });
    expect(series).toEqual([
      { at: 999, rating: 1000 },
      { at: 1_000, rating: 1016 },
      { at: 9_000, rating: 1016 },
    ]);
  });

  it("does not repeat the last point when the standing agrees with it at the same moment", () => {
    const series = buildRatingSeries([{ endedAt: 1_000, before: 1000, after: 1016 }], { rating: 1016, at: 1_000 });
    expect(series).toHaveLength(2);
  });

  it("is a single point for a standing with no matches, and empty for nothing", () => {
    expect(buildRatingSeries([], { rating: 1000, at: 5 })).toEqual([{ at: 5, rating: 1000 }]);
    expect(buildRatingSeries([])).toEqual([]);
  });

  it("skips rows with values that are not numbers", () => {
    expect(buildRatingSeries([{ endedAt: Number.NaN, before: 1, after: 2 }])).toEqual([]);
  });
});

describe("downsample", () => {
  const long: RatingPoint[] = Array.from({ length: 1_000 }, (_, i) => ({ at: i, rating: i === 437 ? 5_000 : 1_000 + (i % 7) }));

  it("keeps short series as they are", () => {
    expect(downsample(long.slice(0, 10), 160)).toHaveLength(10);
  });

  it("never reads past the end, with the peak at the last point or already on the grid", () => {
    for (const length of [161, 162, 200, 319, 1_000]) {
      const rising: RatingPoint[] = Array.from({ length }, (_, i) => ({ at: i, rating: i }));
      const thin = downsample(rising, 160);
      expect(thin.every((p) => p !== undefined)).toBe(true);
      expect(thin.length).toBeLessThanOrEqual(160);
      expect(thin.at(-1)).toEqual(rising.at(-1)!);
    }
    const onGrid: RatingPoint[] = Array.from({ length: 317 }, (_, i) => ({ at: i, rating: i === 2 ? 9 : 0 }));
    expect(downsample(onGrid, 160).every((p) => p !== undefined)).toBe(true);
  });

  it("caps the count and keeps the first point, the last point and the peak", () => {
    const thin = downsample(long, 160);
    expect(thin.length).toBeLessThanOrEqual(160);
    expect(thin[0]).toEqual(long[0]!);
    expect(thin.at(-1)).toEqual(long.at(-1)!);
    expect(thin.some((p) => p.rating === 5_000)).toBe(true);
    expect(thin.map((p) => p.at)).toEqual(thin.map((p) => p.at).toSorted((a, b) => a - b));
  });
});

describe("niceTicks and ratingExtent", () => {
  it("covers the range on round steps", () => {
    expect(niceTicks(987, 1342, 4)).toEqual([900, 1000, 1100, 1200, 1300, 1400]);
    expect(niceTicks(1000, 1000)).toEqual([950, 1000, 1050]);
    expect(niceTicks(1000, 1001)).toEqual([1000, 1001]);
    expect(niceTicks(1000, 1003)).toEqual([1000, 1001, 1002, 1003]);
  });

  it("finds the extremes across lines", () => {
    expect(ratingExtent([[{ at: 0, rating: 5 }], [{ at: 0, rating: -3 }, { at: 1, rating: 9 }]])).toEqual([-3, 9]);
    expect(ratingExtent([[]])).toBeNull();
  });
});

describe("chart geometry", () => {
  const frame = { width: 200, height: 100, left: 0, right: 0, top: 0, bottom: 0 };
  const line: RatingPoint[] = [
    { at: 0, rating: 1000 },
    { at: 50, rating: 1100 },
    { at: 100, rating: 1050 },
  ];
  const s = scales(frame, [line], 0, 100);

  it("draws steps: flat until the next match, then straight to the new rating", () => {
    expect(stepPath(line, s)).toBe(`M0 ${s.y(1000)}H100V${s.y(1100)}H200V${s.y(1050)}`);
    expect(areaPath(line, s, 100)).toEndWith("V100H0Z");
    expect(stepPath([], s)).toBe("");
  });

  it("maps pixels back to time within the domain", () => {
    expect(s.at(100)).toBe(50);
    expect(s.at(-20)).toBe(0);
    expect(s.at(999)).toBe(100);
  });

  it("reads a line's rating at a moment, and nothing outside it", () => {
    expect(ratingAt(line, 75)).toBe(1100);
    expect(ratingAt(line, 100)).toBe(1050);
    expect(ratingAt(line, -1)).toBeNull();
    expect(ratingAt(line, 101)).toBeNull();
  });

  it("snaps to the nearest moment any line changes", () => {
    const snaps = moments([line, [{ at: 30, rating: 1 }]]);
    expect(snaps).toEqual([0, 30, 50, 100]);
    expect(nearest(snaps, 38)).toBe(30);
    expect(nearest(snaps, 41)).toBe(50);
    expect(nearest([], 1)).toBeNull();
  });
});

describe("names and modes", () => {
  it("strips colour tags and icon glyphs from a name", () => {
    expect(plainGameText("[scarlet]Red[]\ue800 [[x]")).toBe("Red [x]");
  });

  it("finds a server's mode from its name, then from the mode it reports", () => {
    expect(serverMode("mini-pvp", "pvp")?.id).toBe("pvp");
    expect(serverMode("hexed-1", "pvp")?.id).toBe("hexed");
    expect(serverMode("node-3", "survival")?.id).toBe("surv");
    expect(serverMode("node-3", null)).toBeNull();
  });
});
