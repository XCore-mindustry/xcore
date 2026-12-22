import "server-only";
import type { Db, Document } from "mongodb";
import { getGameDb } from "./db";
import { safeInt } from "./stats";
import { isPid } from "@/lib/pid";
import {
  buildRatingSeries,
  downsample,
  type RatedMatchRow,
  type RatingPoint,
} from "@/lib/rating-series";

/**
 * Rating history and the season race, read from data the plugin already stores:
 * `rating_matches` (rating before/after per counted participant), `rating_standings`
 * (the current rating) and `rating_seasons` (name, dates, status). Nothing new is collected.
 * Like every public reader, this returns pid and nickname, never a uuid.
 */

export const RACE_LADDERS = ["minipvp", "hexed"] as const;
export type RaceLadder = (typeof RACE_LADDERS)[number];

/** How many leaders the race draws. Ten lines is the most one chart can carry with emphasis. */
export const RACE_SIZE = 10;
/** The newest matches a single line reads; older ones are rarely visible at chart width anyway. */
const MAX_MATCHES_PER_LINE = 1_000;
/** More seasons than the picker will hold for years. */
const MAX_SEASONS = 100;
const QUERY_TIMEOUT_MS = 3_000;

export type SeasonStatus = "ACTIVE" | "CLOSING" | "ARCHIVED";

export type RaceLine = {
  rank: number;
  pid: number | null;
  nickname: string;
  rating: number;
  matches: number;
  wins: number;
  points: RatingPoint[];
};

export type SeasonRace = {
  ladder: RaceLadder;
  season: number;
  name: string;
  status: SeasonStatus;
  startsAt: number | null;
  endsAt: number | null;
  /** The moment the lines end: now, or the season's end once it is over. */
  asOf: number;
  /** Players with a standing this season. */
  participants: number;
  lines: RaceLine[];
};

export function isRaceLadder(value: unknown): value is RaceLadder {
  return typeof value === "string" && (RACE_LADDERS as readonly string[]).includes(value);
}

function epoch(value: unknown): number | null {
  if (value instanceof Date) return Number.isNaN(value.getTime()) ? null : value.getTime();
  if (typeof value === "number" && Number.isFinite(value) && value > 0) return value;
  if (typeof value === "string") {
    const parsed = Date.parse(value);
    return Number.isNaN(parsed) ? null : parsed;
  }
  return null;
}

function seasonStatus(value: unknown): SeasonStatus {
  return value === "CLOSING" || value === "ARCHIVED" ? value : "ACTIVE";
}

export type SeasonRef = { number: number; status: SeasonStatus };

/** Every season of a ladder, newest first, for the season picker. */
export async function getSeasons(ladder: RaceLadder, db?: Db): Promise<SeasonRef[]> {
  const database = db ?? (await getGameDb());
  const docs = await database
    .collection("rating_seasons")
    .find({ ladder }, { projection: { number: 1, status: 1, _id: 0 }, maxTimeMS: QUERY_TIMEOUT_MS })
    .sort({ number: -1 })
    .limit(MAX_SEASONS)
    .toArray();
  return docs
    .map((doc) => ({ number: safeInt(doc.number), status: seasonStatus(doc.status) }))
    .filter((season) => season.number > 0);
}

/** The newest counted, rated matches of one player in one season, as rows for the series builder. */
async function matchRows(db: Db, ladder: string, season: number, uuid: string): Promise<RatedMatchRow[]> {
  const docs = await db
    .collection("rating_matches")
    .find(
      // Eligibility is part of the query so the limit counts only matches that draw a step.
      {
        ladder,
        season,
        rated: { $ne: false },
        participants: { $elemMatch: { uuid, counted: { $ne: false } } },
      },
      {
        projection: { _id: 0, ended_at: 1, endedAt: 1, rated: 1, participants: { $elemMatch: { uuid } } },
        maxTimeMS: QUERY_TIMEOUT_MS,
      },
    )
    .sort({ ended_at: -1, _id: -1 })
    .limit(MAX_MATCHES_PER_LINE)
    .toArray();
  const rows: RatedMatchRow[] = [];
  for (const doc of docs) {
    if (doc.rated === false) continue;
    const participant = Array.isArray(doc.participants) ? (doc.participants[0] as Document | undefined) : undefined;
    if (!participant || participant.counted === false) continue;
    const before = participant.rating_before ?? participant.ratingBefore;
    const after = participant.rating_after ?? participant.ratingAfter;
    const endedAt = epoch(doc.ended_at ?? doc.endedAt);
    if (before == null || after == null || endedAt === null) continue;
    rows.push({ endedAt, before: safeInt(before), after: safeInt(after) });
  }
  return rows;
}

/** A player's rating line through one season of one ladder, or null for an unknown player. */
export async function getRatingHistory(
  pid: number,
  ladder: string,
  season: number,
  db?: Db,
): Promise<RatingPoint[] | null> {
  if (!isPid(pid) || !ladder || !Number.isSafeInteger(season) || season < 1) return null;
  const database = db ?? (await getGameDb());
  const player = await database
    .collection("players")
    .findOne({ pid }, { projection: { uuid: 1, _id: 0 }, maxTimeMS: QUERY_TIMEOUT_MS });
  const uuid = player?.uuid ? String(player.uuid) : "";
  if (!uuid) return null;
  const [rows, standing, seasonDoc] = await Promise.all([
    matchRows(database, ladder, season, uuid),
    database
      .collection("rating_standings")
      .findOne({ ladder, season, player_uuid: uuid }, { projection: { rating: 1, _id: 0 }, maxTimeMS: QUERY_TIMEOUT_MS }),
    database
      .collection("rating_seasons")
      .findOne({ ladder, number: season }, { projection: { ends_at: 1, status: 1, _id: 0 }, maxTimeMS: QUERY_TIMEOUT_MS }),
  ]);
  const asOf = lineEnd(seasonDoc, Date.now());
  const current = standing ? { rating: safeInt(standing.rating), at: asOf } : null;
  return downsample(buildRatingSeries(rows, current));
}

/** Lines stop at the season's end once it is over, otherwise at now. */
function lineEnd(seasonDoc: Document | null, now: number): number {
  const endsAt = epoch(seasonDoc?.ends_at);
  return seasonDoc && seasonStatus(seasonDoc.status) !== "ACTIVE" && endsAt !== null ? Math.min(now, endsAt) : now;
}

/**
 * The season's top ten with each leader's rating line. Without `season` it reads the active
 * season, or the latest one when none is active. Null when the ladder has no such season.
 */
export async function getSeasonRace(ladder: RaceLadder, season?: number, db?: Db): Promise<SeasonRace | null> {
  const database = db ?? (await getGameDb());
  const seasons = database.collection("rating_seasons");
  const seasonDoc =
    season !== undefined
      ? await seasons.findOne({ ladder, number: season }, { maxTimeMS: QUERY_TIMEOUT_MS })
      : ((await seasons.findOne({ ladder, status: "ACTIVE" }, { sort: { number: -1 }, maxTimeMS: QUERY_TIMEOUT_MS })) ??
        (await seasons.findOne({ ladder }, { sort: { number: -1 }, maxTimeMS: QUERY_TIMEOUT_MS })));
  if (!seasonDoc) return null;

  const number = safeInt(seasonDoc.number, 1);
  const standings = database.collection("rating_standings");
  const filter = { ladder, season: number };
  const [leaders, participants] = await Promise.all([
    standings
      .find(filter, {
        projection: { player_uuid: 1, rating: 1, matches: 1, wins: 1, _id: 0 },
        maxTimeMS: QUERY_TIMEOUT_MS,
      })
      .sort({ rating: -1, player_uuid: 1 })
      .limit(RACE_SIZE)
      .toArray(),
    standings.countDocuments(filter, { maxTimeMS: QUERY_TIMEOUT_MS }),
  ]);

  const uuids = leaders.map((doc) => String(doc.player_uuid ?? "")).filter(Boolean);
  const players = uuids.length
    ? await database
        .collection("players")
        .find({ uuid: { $in: uuids } }, { projection: { uuid: 1, pid: 1, nickname: 1, _id: 0 }, maxTimeMS: QUERY_TIMEOUT_MS })
        .toArray()
    : [];
  const byUuid = new Map(players.map((doc) => [String(doc.uuid), doc]));
  const asOf = lineEnd(seasonDoc, Date.now());

  const lines = await Promise.all(
    leaders.map(async (doc, index): Promise<RaceLine> => {
      const uuid = String(doc.player_uuid ?? "");
      const player = byUuid.get(uuid);
      const rating = safeInt(doc.rating);
      const rows = uuid ? await matchRows(database, ladder, number, uuid) : [];
      return {
        rank: index + 1,
        pid: isPid(player?.pid) ? player.pid : null,
        nickname: player?.nickname ? String(player.nickname) : "Unknown",
        rating,
        matches: safeInt(doc.matches),
        wins: safeInt(doc.wins),
        points: downsample(buildRatingSeries(rows, { rating, at: asOf })),
      };
    }),
  );

  return {
    ladder,
    season: number,
    name: seasonDoc.name ? String(seasonDoc.name) : "",
    status: seasonStatus(seasonDoc.status),
    startsAt: epoch(seasonDoc.starts_at),
    endsAt: epoch(seasonDoc.ends_at),
    asOf,
    participants,
    lines,
  };
}
