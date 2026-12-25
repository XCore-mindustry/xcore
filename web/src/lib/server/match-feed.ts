import "server-only";
import type { Db, Document, MongoClient } from "mongodb";

const PAGE_TIMEOUT_MS = 2_000;
const COUNT_TIMEOUT_MS = 10_000;
/** How old the total of the whole feed may get before a visit counts it again. */
const TOTAL_FRESH_MS = 60_000;
/** With fewer games and fewer rated matches than this, one query over all of a player's matches is quick enough. */
const SMALL_ACCOUNT = 500;
const DAY_MS = 86_400_000;

/** A server with nobody online can still cycle through games; those are not matches anyone played. */
export const PLAYED = { "player_stats.0": { $exists: true } };

const MATCH_ID = { $ifNull: ["$match_id", { $toString: "$_id" }] };
const SORT_TIME = { $convert: {
  input: { $ifNull: ["$started_at", { $ifNull: ["$created_at", "$ended_at"] }] },
  to: "date", onError: null, onNull: null,
} };

type FeedPage = { matchIds: string[]; total: number };

/** The games and the rated matches in one stream; the same match may be in both. A null filter leaves its side out. */
function bothSides(games: Document | null, ratings: Document | null, fields: Document, limit?: number): Document[] {
  const read = [...(limit ? [{ $limit: limit }] : []), { $project: { _id: 0, ...fields } }];
  const stages: Document[] = [{ $match: games ?? { _id: { $exists: false } } }, ...read];
  if (ratings) stages.push({ $unionWith: { coll: "rating_matches", pipeline: [{ $match: ratings }, ...read] } });
  return stages;
}

function newestFirst(games: Document | null, ratings: Document | null, limit?: number): Document[] {
  return [
    ...bothSides(games, ratings, { matchId: MATCH_ID, sortTime: SORT_TIME }, limit),
    { $group: { _id: "$matchId", sortTime: { $max: "$sortTime" } } },
    { $sort: { sortTime: -1, _id: 1 } },
  ];
}

/**
 * A page of the matches the filters keep. Reads every one of them, so it suits one player's matches, not all.
 * With a `limit` it reads no more than that from either side.
 */
export async function filteredFeed(
  db: Db, games: Document | null, ratings: Document | null, skip: number, size: number, limit?: number,
): Promise<FeedPage> {
  const [selected] = await db.collection("games_v2").aggregate<{
    items: { _id: string }[]; total: { value: number }[];
  }>([
    ...newestFirst(games, ratings, limit),
    { $facet: { items: [{ $skip: skip }, { $limit: size }], total: [{ $count: "value" }] } },
  ], { allowDiskUse: true, timeoutMS: PAGE_TIMEOUT_MS }).toArray();
  return { matchIds: selected?.items.map((row) => row._id) ?? [], total: selected?.total[0]?.value ?? 0 };
}

/**
 * A page of one player's matches: the same rows, order and total as `filteredFeed`. With `counted` off the
 * total only covers the page.
 *
 * Like `wholeFeed` it leaves out the matches known to be too old for the page. The indexes of a player's
 * matches end with `ended_at`, so that is what is compared: a match that ended before some time also started
 * before it. The day is for a clock set back during a game. Rows without a usable start or end stay in.
 */
export async function playerFeed(db: Db, uuid: string, skip: number, size: number, counted = true): Promise<FeedPage> {
  const games = db.collection("games_v2"), ratings = db.collection("rating_matches");
  const played = { ...PLAYED, "player_stats.uuid": uuid }, rated = { "participants.uuid": uuid };
  const timeoutMS = PAGE_TIMEOUT_MS, needed = skip + size;
  const upTo = counted ? {} : { limit: Math.max(SMALL_ACCOUNT, needed) };
  const [feed, gameCount, ratingCount] = await Promise.all([
    filteredFeed(db, played, rated, skip, size, SMALL_ACCOUNT),
    games.countDocuments({ "player_stats.uuid": uuid }, { ...upTo, timeoutMS }),
    ratings.countDocuments(rated, { ...upTo, timeoutMS }),
  ]);
  if (gameCount < SMALL_ACCOUNT && ratingCount < SMALL_ACCOUNT) return feed;
  if (gameCount < needed) return filteredFeed(db, played, rated, skip, size);

  const [[newest], ladders] = await Promise.all([
    games.aggregate<{ count: number; start: number }>([
      { $match: { ...played, started_at: { $gt: 0 } } }, { $sort: { ended_at: -1 } }, { $limit: needed },
      { $group: { _id: null, count: { $sum: 1 }, start: { $min: "$started_at" } } },
    ], { allowDiskUse: true, timeoutMS }).toArray(),
    ratings.distinct("ladder", {}, { timeoutMS }),
  ]);
  if (!newest || newest.count < needed) return filteredFeed(db, played, rated, skip, size);

  const since = Number(newest.start) - DAY_MS;
  const readPage = async () => {
    const rows = await games.aggregate<{ _id: string }>([
      ...newestFirst(
        { $or: [{ ended_at: { $gte: since } }, { ended_at: { $not: { $gt: 0 } } }, { started_at: { $not: { $gt: 0 } } }]
          .map((kept) => ({ ...played, ...kept })) },
        { $or: [{ $gte: new Date(since) }, { $not: { $gt: new Date(0) } }]
          .map((ended_at) => ({ ladder: { $in: [...ladders, null] }, ...rated, ended_at })) },
      ),
      { $skip: skip }, { $limit: size },
    ], { allowDiskUse: true, timeoutMS }).toArray();
    return rows.map((row) => row._id);
  };
  const [matchIds, total] = await Promise.all([
    readPage(), counted ? playerTotal(db, uuid, gameCount, ratingCount, () => countMatches(db, played, rated)) : 0,
  ]);
  return { matchIds, total: Math.max(total, skip + matchIds.length) };
}

/**
 * A page of all matches. The matches are always read live; the total may be up to a minute old.
 *
 * Each game is another match, so when `skip + size` games started at or after some time, no match that
 * started before it can be on the page. Rows known to be older are left out before the grouping. `$not $lt`
 * keeps a row without a usable start, which sorts by another field.
 */
export async function wholeFeed(db: Db, skip: number, size: number): Promise<FeedPage> {
  const games = db.collection("games_v2");
  const readPage = async () => {
    const [last] = await games
      .find({ ...PLAYED, started_at: { $gt: 0 } }, { projection: { _id: 0, started_at: 1 }, timeoutMS: PAGE_TIMEOUT_MS })
      .sort({ started_at: -1 }).skip(skip + size - 1).limit(1).toArray();
    const since = (time: unknown) => (last ? { started_at: { $not: { $lt: time } } } : {});
    const rows = await games.aggregate<{ _id: string }>([
      ...newestFirst({ ...PLAYED, ...since(last?.started_at) }, since(new Date(last?.started_at))),
      { $skip: skip }, { $limit: size },
    ], { allowDiskUse: true, timeoutMS: PAGE_TIMEOUT_MS }).toArray();
    return rows.map((row) => row._id);
  };
  const [matchIds, counted] = await Promise.all([readPage(), recentTotal(db)]);
  // Matches on the page may be newer than the count.
  return { matchIds, total: matchIds.length ? Math.max(counted, skip + matchIds.length) : counted };
}

export async function countMatches(db: Db, games: Document = PLAYED, ratings: Document = {}): Promise<number> {
  const [counted] = await db.collection("games_v2").aggregate<{ value: number }>([
    ...bothSides(games, ratings, { matchId: MATCH_ID }),
    { $group: { _id: "$matchId" } },
    { $count: "value" },
  ], { allowDiskUse: true, timeoutMS: COUNT_TIMEOUT_MS }).toArray();
  return counted?.value ?? 0;
}

type Total = { value?: number; readAt: number; pending?: Promise<number> };
/** By client and database name: the driver makes a new `Db` for every call. */
const totals = new WeakMap<MongoClient, Map<string, Total>>();

function totalOf(db: Db): Total {
  const byName = totals.get(db.client) ?? new Map<string, Total>();
  totals.set(db.client, byName);
  const total = byName.get(db.databaseName) ?? { readAt: 0 };
  byName.set(db.databaseName, total);
  return total;
}

/** Only the first visit waits for the count. Later ones get the last total while one query refreshes it. */
async function recentTotal(db: Db): Promise<number> {
  const total = totalOf(db);
  if (!total.pending && (total.value === undefined || Date.now() - total.readAt >= TOTAL_FRESH_MS)) {
    total.pending = countMatches(db)
      .then((value) => {
        total.readAt = Date.now();
        return (total.value = value);
      })
      .finally(() => (total.pending = undefined));
    // A failed refresh keeps the last total and the next visit tries again; a visit that has none awaits the same promise and sees the error.
    total.pending.catch(() => {});
  }
  return total.value ?? total.pending!;
}

type PlayerTotal = { games: number; ratings: number; total: Promise<number> };
const playerTotals = new WeakMap<MongoClient, Map<string, PlayerTotal>>();

/** Counts again only when the player has another number of games or rated matches than at the last count. */
function playerTotal(db: Db, uuid: string, games: number, ratings: number, count: () => Promise<number>): Promise<number> {
  const byPlayer = playerTotals.get(db.client) ?? new Map<string, PlayerTotal>();
  playerTotals.set(db.client, byPlayer);
  const key = `${db.databaseName}/${uuid}`, known = byPlayer.get(key);
  if (known?.games === games && known.ratings === ratings) return known.total;
  const counted = { games, ratings, total: count() };
  byPlayer.set(key, counted);
  // Visits that wait for this count see its error; the next one counts again.
  counted.total.catch(() => { if (byPlayer.get(key) === counted) byPlayer.delete(key); });
  return counted.total;
}
