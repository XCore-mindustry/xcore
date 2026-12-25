import { afterEach, beforeEach, describe, expect, test } from "bun:test";
import type { Db, Document } from "mongodb";
import { getGameDb } from "../src/lib/server/db";
import { filteredFeed, PLAYED, playerFeed } from "../src/lib/server/match-feed";
import { listMatches } from "../src/lib/server/stats";

const START = Date.UTC(2026, 0, 1), MINUTE = 60_000;

/** The indexes the plugin creates: V8__CreatePlayerTotals, GameDataRepository and MongoMatchStore. */
async function createIndexes(db: Db) {
  const games = db.collection("games_v2"), ratings = db.collection("rating_matches");
  await games.createIndex({ started_at: -1 });
  await games.createIndex({ "player_stats.uuid": 1 });
  await games.createIndex({ "player_stats.uuid": 1, ended_at: 1, _id: 1 });
  await games.createIndex({ match_id: 1 }, { unique: true, sparse: true });
  await ratings.createIndex({ match_id: 1 });
  await ratings.createIndex({ ladder: 1, "participants.uuid": 1, ended_at: -1, _id: -1 });
  await ratings.createIndex({ "participants.uuid": 1 });
}

describe.skipIf(process.env.XCORE_WEB_INTEGRATION !== "1")("a player with many matches", () => {
  let db: Db;
  beforeEach(async () => {
    db = (await getGameDb()).client.db(`${process.env.MONGO_DB_NAME}_player_feed`);
    await db.dropDatabase();
  });
  afterEach(async () => {
    await db.dropDatabase();
  });

  test("every page has the rows, order and total of the whole history", async () => {
    let seed = 7;
    const random = (below: number) => (seed = (seed * 48_271) % 2_147_483_647) % below;
    const pick = <T>(values: T[]) => values[random(values.length)]!;
    const games: Document[] = [], ratings: Document[] = [];
    for (let i = 0; i < 1_600; i++) {
      const match_id = `match-${random(1_000_000)}-${i}`;
      // Few distinct times, so many matches tie and a page often ends inside a tie.
      const time = START + random(900) * 60 * MINUTE, end = time + random(3) * 20 * MINUTE;
      const row = { uuid: random(8) ? "a" : "b" };
      const kind = random(10);
      if (kind !== 0) games.push({
        ...(random(15) ? { match_id } : {}),
        ...(random(15) ? { started_at: random(15) ? time : pick([0, null, "unknown"]) } : {}),
        // Written when the match was saved, which may be days later.
        ...(random(6) ? { created_at: end + random(3) * 2_880 * MINUTE } : {}),
        // The clock may be set back during a game.
        ...(random(15) ? { ended_at: random(15) ? end : pick([0, null, "unknown", time - 600 * MINUTE]) } : {}),
        // A merged account may have played both sides of a match.
        player_stats: random(20) ? (random(20) ? [row, { uuid: "c" }] : [row, row]) : [],
      });
      for (const ladder of kind < 4 ? ["minipvp"] : kind === 4 ? ["minipvp", "hexed"] : []) ratings.push({
        ladder, match_id, participants: [row],
        ...(random(8) ? { started_at: new Date(time + random(3) * MINUTE) } : {}),
        ...(random(15) ? { ended_at: new Date(end) } : {}),
      });
    }
    await db.collection("games_v2").insertMany(games);
    await db.collection("rating_matches").insertMany(ratings);
    for (const indexed of [false, true]) {
      if (indexed) await createIndexes(db);
      for (const [uuid, size] of [["a", 25], ["a", 10], ["b", 25], ["nobody", 25]] as const) {
        const history = (skip: number) =>
          filteredFeed(db, { ...PLAYED, "player_stats.uuid": uuid }, { "participants.uuid": uuid }, skip, size);
        const pages = Math.ceil((await history(0)).total / size);
        for (let page = 0; page <= pages; page += page < 3 || page > pages - 4 ? 1 : 5) {
          const expected = await history(page * size);
          expect(await playerFeed(db, uuid, page * size, size)).toEqual(expected);
          expect((await playerFeed(db, uuid, page * size, size, false)).matchIds).toEqual(expected.matchIds);
        }
      }
    }
  }, 60_000);

  test("a page reads its own matches, and the total is counted again only after a new match", async () => {
    const MATCHES = 4_000, SIZE = 25;
    const match = (i: number) => ({
      match_id: `match-${i}`, started_at: START + i * 60 * MINUTE, ended_at: START + i * 60 * MINUTE + 20 * MINUTE,
      player_stats: [{ uuid: "a" }],
    });
    await db.collection("players").insertOne({ uuid: "a", pid: 7 });
    await db.collection("games_v2").insertMany(Array.from({ length: MATCHES }, (_, i) => match(i)));
    await db.collection("rating_matches").insertMany(Array.from({ length: MATCHES }, (_, i) => ({
      ladder: "minipvp", match_id: `match-${i}`, participants: [{ uuid: "a" }],
      started_at: new Date(match(i).started_at), ended_at: new Date(match(i).ended_at),
    })));
    await createIndexes(db);
    const documentsRead = async (list: () => Promise<unknown>) => {
      await db.command({ profile: 2 });
      await list();
      await db.command({ profile: 0 });
      const read = await db.collection("system.profile").find({ ns: /\.(games_v2|rating_matches)$/ }).toArray();
      await db.collection("system.profile").drop();
      return read.reduce((sum, op) => sum + (op.docsExamined ?? 0), 0);
    };
    const list = () => listMatches({ pid: 7, pageSize: SIZE }, db);

    // At most the 500 matches of a small account from each side and again for the rows; the whole history is 8,000 and more.
    const page = 2_000;
    expect(await documentsRead(() => listMatches({ pid: 7, pageSize: SIZE, uncounted: true }, db))).toBeLessThan(page);
    expect((await list()).total).toBe(MATCHES);
    expect(await documentsRead(list)).toBeLessThan(page);

    await db.collection("games_v2").insertOne(match(MATCHES));
    const after = await list();
    expect(after.total).toBe(MATCHES + 1);
    expect(after.totalPages).toBe(161);
    expect(after.items[0]?.matchId).toBe(`match-${MATCHES}`);
  });
});
