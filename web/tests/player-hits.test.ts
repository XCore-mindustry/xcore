import { afterEach, describe, expect, spyOn, test } from "bun:test";
import { NextRequest } from "next/server";
import { GET } from "../src/app/api/players/route";
import { worthSearching } from "../src/lib/player-hits";
import * as stats from "../src/lib/server/stats";

let restore = () => {};
afterEach(() => {
  restore();
  restore = () => {};
});

const ask = (q?: string) =>
  GET(new NextRequest(`https://xcore.example/api/players${q === undefined ? "" : `?q=${encodeURIComponent(q)}`}`));

function mockSearch() {
  const search = spyOn(stats, "searchPlayers");
  restore = () => search.mockRestore();
  return search;
}

describe("/api/players", () => {
  test("answers with a player's public fields and nothing else", async () => {
    const player = { pid: 7, nickname: "Fox", username: "fox", online: true, totalPlayTime: 90, uuid: "private", activeBadge: null, createdAt: null };
    const search = mockSearch().mockResolvedValue({ items: [player], total: 12, page: 1, totalPages: 2, pageSize: 6 });
    const response = await ask("  fox ");
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({
      items: [{ pid: 7, nickname: "Fox", username: "fox", online: true }],
      total: 12,
    });
    expect(search.mock.calls[0]?.slice(0, 2)).toEqual(["fox", 1]);
  });

  test("refuses an empty or oversized query without asking the database", async () => {
    const search = mockSearch();
    for (const q of [undefined, "", "   ", "x".repeat(65)]) expect((await ask(q)).status).toBe(400);
    expect(search).not.toHaveBeenCalled();
  });

  test("a failed search is a 503 that is not cached and says nothing about the cause", async () => {
    mockSearch().mockRejectedValue(new Error("mongodb://secret"));
    const response = await ask("fox");
    expect(response.status).toBe(503);
    expect(response.headers.get("cache-control")).toBe("no-store");
    expect(await response.text()).not.toContain("secret");
  });
});

test("one letter is not worth a search, one digit can be a whole player ID", () => {
  expect(["f", "", "é"].some(worthSearching)).toBe(false);
  expect(["7", "fo", "-1"].every(worthSearching)).toBe(true);
});
