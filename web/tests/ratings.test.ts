import { describe, expect, it } from "bun:test";
import type { Db } from "mongodb";

const { getRatingHistory, getSeasonRace, getSeasons } = await import("../src/lib/server/ratings");

/* eslint-disable @typescript-eslint/no-explicit-any */
type Doc = Record<string, any>;

function field(doc: Doc, path: string): any[] {
  return path.split(".").reduce<any[]>(
    (values, key) => values.flatMap((v) => (Array.isArray(v) ? v.map((x) => x?.[key]) : [v?.[key]])),
    [doc],
  );
}

function matches(doc: Doc, filter: Doc): boolean {
  return Object.entries(filter).every(([key, want]) => {
    const have = field(doc, key);
    if (want && typeof want === "object" && "$in" in want) return have.some((v) => want.$in.includes(v));
    if (want && typeof want === "object" && "$ne" in want) return !have.includes(want.$ne);
    if (want && typeof want === "object" && "$elemMatch" in want)
      return have.some((list) => Array.isArray(list) && list.some((item) => matches(item, want.$elemMatch)));
    return have.includes(want);
  });
}

/** Just enough of a collection for these readers: filters, sort, limit and the $elemMatch projection. */
function collection(docs: Doc[]) {
  const project = (doc: Doc, projection?: Doc) => {
    const elem = projection?.participants?.$elemMatch;
    if (!elem) return { ...doc };
    return { ...doc, participants: (doc.participants ?? []).filter((p: Doc) => matches(p, elem)).slice(0, 1) };
  };
  const find = (filter: Doc = {}, options: Doc = {}) => {
    let rows = docs.filter((d) => matches(d, filter));
    const cursor = {
      sort(spec: Doc) {
        const keys = Object.entries(spec);
        rows = rows.toSorted((a, b) => {
          for (const [key, dir] of keys) {
            const x = a[key] instanceof Date ? a[key].getTime() : a[key];
            const y = b[key] instanceof Date ? b[key].getTime() : b[key];
            if (x !== y) return (x < y ? -1 : 1) * (dir as number);
          }
          return 0;
        });
        return cursor;
      },
      limit(n: number) {
        rows = rows.slice(0, n);
        return cursor;
      },
      async toArray() {
        return rows.map((d) => project(d, options.projection));
      },
    };
    return cursor;
  };
  return {
    find,
    async findOne(filter: Doc = {}, options: Doc = {}) {
      const cursor = find(filter, options);
      if (options.sort) cursor.sort(options.sort);
      return (await cursor.toArray())[0] ?? null;
    },
    async countDocuments(filter: Doc = {}) {
      return docs.filter((d) => matches(d, filter)).length;
    },
  };
}

function database(data: Record<string, Doc[]>): Db {
  return { collection: (name: string) => collection(data[name] ?? []) } as unknown as Db;
}

const day = (n: number) => new Date(Date.UTC(2026, 11, n));

function match(id: string, ended: Date, rows: [string, number, number, boolean?][], extra: Doc = {}): Doc {
  return {
    _id: id,
    ladder: "minipvp",
    season: 3,
    ended_at: ended,
    rated: true,
    participants: rows.map(([uuid, before, after, counted = true]) => ({
      uuid,
      name: uuid,
      rating_before: before,
      rating_after: after,
      counted,
    })),
    ...extra,
  };
}

const data = () => ({
  players: [
    { uuid: "u-ann", pid: 7, nickname: "[gold]Ann" },
    { uuid: "u-bob", pid: 8, nickname: "Bob" },
  ],
  rating_seasons: [
    { ladder: "minipvp", number: 2, status: "ARCHIVED", name: "Old", starts_at: day(1), ends_at: day(2) },
    { ladder: "minipvp", number: 3, status: "ACTIVE", name: "Winter", starts_at: day(1), ends_at: new Date(Date.now() + 5 * 86_400_000) },
  ],
  rating_standings: [
    { ladder: "minipvp", season: 3, player_uuid: "u-bob", rating: 1040, matches: 2, wins: 2 },
    { ladder: "minipvp", season: 3, player_uuid: "u-ann", rating: 1060, matches: 2, wins: 1 },
    { ladder: "minipvp", season: 2, player_uuid: "u-ann", rating: 900, matches: 1, wins: 0 },
  ],
  rating_matches: [
    match("m1", day(3), [["u-ann", 1000, 990], ["u-bob", 1000, 1020]]),
    match("m2", day(4), [["u-ann", 990, 1010], ["u-bob", 1020, 1040]]),
    match("m3", day(5), [["u-ann", 1010, 1010, false]]),
    match("m4", day(6), [["u-ann", 1010, 1500]], { rated: false }),
    match("m5", new Date(Date.UTC(2026, 11, 1, 12)), [["u-ann", 1010, 1999]], { season: 2 }),
    match("m6", day(8), [["u-ann", 1010, 1999]], { ladder: "hexed" }),
  ],
});

describe("getRatingHistory", () => {
  it("follows a player's counted, rated matches of one season and ends at the standing", async () => {
    const points = await getRatingHistory(7, "minipvp", 3, database(data()));
    expect(points?.map((p) => p.rating)).toEqual([1000, 990, 1010, 1060]);
    expect(points?.[1]?.at).toBe(day(3).getTime());
  });

  it("lets only drawable matches count toward the read limit", async () => {
    const db = data();
    // Newer than every counted match: unrated or not counted, so none of them draws a step.
    for (let i = 0; i < 1_100; i++)
      db.rating_matches.push(match(`x${i}`, day(10), [["u-ann", 1010, 1010, false]], i % 2 ? { rated: false } : {}));
    const points = await getRatingHistory(7, "minipvp", 3, database(db));
    expect(points?.map((p) => p.rating)).toEqual([1000, 990, 1010, 1060]);
  });

  it("is null for an unknown player and for nonsense input", async () => {
    expect(await getRatingHistory(99, "minipvp", 3, database(data()))).toBeNull();
    expect(await getRatingHistory(7, "minipvp", 0, database(data()))).toBeNull();
  });

  it("stops at the end of a season that is over", async () => {
    const points = await getRatingHistory(7, "minipvp", 2, database(data()));
    expect(points?.at(-1)).toEqual({ at: day(2).getTime(), rating: 900 });
  });
});

describe("getSeasons", () => {
  it("lists one ladder's seasons newest first with their status, and skips broken numbers", async () => {
    const db = database({
      rating_seasons: [
        { ladder: "minipvp", number: 1, status: "ARCHIVED" },
        { ladder: "minipvp", number: 3, status: "ACTIVE" },
        { ladder: "minipvp", number: 2, status: "CLOSING" },
        { ladder: "minipvp", number: "x", status: "ACTIVE" },
        { ladder: "hexed", number: 9, status: "ACTIVE" },
      ],
    });
    expect(await getSeasons("minipvp", db)).toEqual([
      { number: 3, status: "ACTIVE" },
      { number: 2, status: "CLOSING" },
      { number: 1, status: "ARCHIVED" },
    ]);
  });
});

describe("getSeasonRace", () => {
  it("reads the active season's leaders in standing order with their lines, and no uuid", async () => {
    const race = await getSeasonRace("minipvp", undefined, database(data()));
    expect(race).not.toBeNull();
    expect(race!.season).toBe(3);
    expect(race!.name).toBe("Winter");
    expect(race!.status).toBe("ACTIVE");
    expect(race!.participants).toBe(2);
    expect(race!.lines.map((l) => [l.rank, l.pid, l.nickname, l.rating])).toEqual([
      [1, 7, "[gold]Ann", 1060],
      [2, 8, "Bob", 1040],
    ]);
    // Bob stopped after his second match; his line still runs to now, where the readout finds him.
    expect(race!.lines[1]!.points.map((p) => p.rating)).toEqual([1000, 1020, 1040, 1040]);
    expect(race!.lines[1]!.points.at(-1)!.at).toBe(race!.asOf);
    expect(race!.endsAt! > race!.asOf).toBe(true);
    expect(JSON.stringify(race)).not.toContain("u-ann");
  });

  it("reads a named season and is null for one that does not exist", async () => {
    expect((await getSeasonRace("minipvp", 2, database(data())))?.status).toBe("ARCHIVED");
    expect(await getSeasonRace("minipvp", 9, database(data()))).toBeNull();
    expect(await getSeasonRace("hexed", undefined, database(data()))).toBeNull();
  });
});
