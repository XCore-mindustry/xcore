import { describe, expect, test } from "bun:test";
import { formatDay, formatTime, groupByDay } from "../src/lib/format";

const now = Date.UTC(2026, 11, 22, 0, 30);

describe("match days", () => {
  test("today and yesterday are named in the page's language, by the UTC day", () => {
    expect(formatDay("2026-12-22", "en", now)).toEqual({ near: "Today", date: "December 22" });
    expect(formatDay("2026-12-21", "ru", now)).toEqual({ near: "Вчера", date: "21 декабря" });
    expect(formatDay("2026-12-21", "uk", now).near).toBe("Учора");
  });

  test("older days carry only their date, and the year once it is another one", () => {
    expect(formatDay("2026-12-20", "en", now)).toEqual({ near: null, date: "December 20" });
    expect(formatDay("2025-12-22", "en", now)).toEqual({ near: null, date: "December 22, 2025" });
  });

  test("a day that has not come yet is not called today", () => {
    expect(formatDay("2026-12-23", "en", now).near).toBeNull();
  });

  test("matches keep their order under the UTC day they ended on", () => {
    const at = ["2026-12-22T00:10:00Z", "2026-12-21T23:59:00Z", "2026-12-21T01:00:00Z", null, "nonsense"];
    expect(groupByDay(at, (value) => value)).toEqual([
      { day: "2026-12-22", items: [at[0]!] },
      { day: "2026-12-21", items: [at[1]!, at[2]!] },
      { day: null, items: [null, "nonsense"] },
    ]);
  });

  test("a day is named once, though matches come by their start and overlap at midnight", () => {
    const at = ["2026-12-22T00:10:00Z", "2026-12-21T23:59:00Z", "2026-12-22T00:05:00Z"];
    expect(groupByDay(at, (value) => value)).toEqual([
      { day: "2026-12-22", items: [at[0]!, at[2]!] },
      { day: "2026-12-21", items: [at[1]!] },
    ]);
  });

  test("a missing time is a dash", () => {
    expect(formatTime(null, "en")).toBe("—");
    expect(formatTime("nonsense", "en")).toBe("—");
    expect(formatTime("2026-12-22T14:05:00Z", "ru")).toBe("14:05");
    expect(formatTime("2026-12-22T14:05:00Z", "en")).toBe("2:05\u00a0PM");
  });
});
