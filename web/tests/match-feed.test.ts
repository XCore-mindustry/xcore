import { afterEach, describe, expect, it, setSystemTime } from "bun:test";
import type { Db } from "mongodb";
import { wholeFeed } from "../src/lib/server/match-feed";

/** Answers the page with `page` match ids and the count with `count`, and tells how often it counted. */
function feedDb(page: string[], count: () => Promise<number>) {
  const state = { counts: 0 };
  const cursor = { sort: () => cursor, skip: () => cursor, limit: () => cursor, toArray: async () => [] };
  const games = {
    find: () => cursor,
    aggregate: (stages: object[]) => ({
      toArray: async () => {
        if (!stages.some((stage) => "$count" in stage)) return page.map((_id) => ({ _id }));
        state.counts++;
        return [{ value: await count() }];
      },
    }),
  };
  return { state, db: { client: {}, collection: () => games } as unknown as Db };
}

describe("total of the whole match feed", () => {
  afterEach(() => setSystemTime());

  it("counts once a minute, and only the first visit waits for it", async () => {
    let total = 100;
    const { db, state } = feedDb(["a", "b"], async () => total);
    setSystemTime(new Date("2026-01-01T00:00:00Z"));

    const together = await Promise.all([wholeFeed(db, 0, 2), wholeFeed(db, 0, 2)]);
    expect(together.map((feed) => feed.total)).toEqual([100, 100]);
    total = 101;
    setSystemTime(new Date("2026-01-01T00:00:59Z"));
    expect((await wholeFeed(db, 0, 2)).total).toBe(100);
    expect(state.counts).toBe(1);

    setSystemTime(new Date("2026-01-01T00:01:00Z"));
    expect((await wholeFeed(db, 0, 2)).total).toBe(100);
    await Bun.sleep(1);
    expect((await wholeFeed(db, 0, 2)).total).toBe(101);
    expect(state.counts).toBe(2);
  });

  it("covers the matches on the page when they are newer than the count", async () => {
    const { db } = feedDb(["a", "b"], async () => 25);
    expect((await wholeFeed(db, 25, 25)).total).toBe(27);
    expect((await wholeFeed(feedDb([], async () => 25).db, 500, 25)).total).toBe(25);
  });

  it("keeps the last total when a refresh fails, and counts again on the next visit", async () => {
    let answer: () => Promise<number> = async () => { throw new Error("down"); };
    const { db } = feedDb(["a"], () => answer());
    setSystemTime(new Date("2026-01-01T00:00:00Z"));
    await expect(wholeFeed(db, 0, 1)).rejects.toThrow("down");
    answer = async () => 7;
    expect((await wholeFeed(db, 0, 1)).total).toBe(7);

    answer = async () => { throw new Error("down"); };
    setSystemTime(new Date("2026-01-01T00:05:00Z"));
    expect((await wholeFeed(db, 0, 1)).total).toBe(7);
    await Bun.sleep(1);

    answer = async () => 8;
    expect((await wholeFeed(db, 0, 1)).total).toBe(7);
    await Bun.sleep(1);
    expect((await wholeFeed(db, 0, 1)).total).toBe(8);
  });
});
