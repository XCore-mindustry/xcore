import "server-only";
import { io } from "next/cache";
import { redisClient } from "./redis";

/**
 * The live server list, built from the heartbeats every game server already publishes to Redis
 * every 30 seconds. A server counts as live while its latest heartbeat is under 90 seconds old.
 *
 * The heartbeat also carries the server's host, port and Discord channel; those never leave this
 * module: the site shows no addresses, players join through the in-game server list.
 */

export const HEARTBEAT_STREAM = "xcore:evt:server:heartbeat";
export const LIVE_WINDOW_MS = 90_000;
/** Far more than one window can hold at one heartbeat per server every 30 seconds. */
const MAX_ENTRIES = 512;

export type LiveServer = {
  name: string;
  description: string | null;
  players: number;
  maxPlayers: number;
  map: string | null;
  wave: number | null;
  mode: string | null;
  tps: number | null;
  version: string;
  /** When the heartbeat reached Redis, epoch milliseconds (from the stream entry id). */
  heardAt: number;
};

type StreamEntry = { id: string; message: Record<string, string | undefined> };

function text(value: unknown, max: number): string | null {
  if (typeof value !== "string") return null;
  const trimmed = value.trim();
  return trimmed ? trimmed.slice(0, max) : null;
}

function count(value: unknown): number | null {
  return Number.isSafeInteger(value) && (value as number) >= 0 ? (value as number) : null;
}

/** One stream entry as a public server view, or null when it is not a valid v1 heartbeat. */
export function parseHeartbeat(entry: StreamEntry): LiveServer | null {
  let payload: unknown;
  try {
    payload = JSON.parse(entry.message.payload_json ?? "null");
  } catch {
    return null;
  }
  if (!payload || typeof payload !== "object") return null;
  const beat = payload as Record<string, unknown>;
  if (beat.messageType !== "server.heartbeat" || beat.messageVersion !== 1) return null;
  const name = text(beat.serverName, 128);
  const players = count(beat.players);
  const maxPlayers = count(beat.maxPlayers);
  const version = text(beat.version, 32);
  const heardAt = Number.parseInt(entry.id, 10);
  if (!name || players === null || maxPlayers === null || !version || !Number.isFinite(heardAt)) return null;
  const map = text(beat.map, 80);
  return {
    name,
    description: text(beat.description, 200),
    players,
    maxPlayers,
    // The plugin sends "-" while no map is loaded.
    map: map === "-" ? null : map,
    wave: count(beat.wave),
    mode: text(beat.mode, 40),
    tps: count(beat.tps),
    version,
    heardAt,
  };
}

/** The newest heartbeat of each server, busiest first. Entries may come in any order. */
export function latestPerServer(entries: readonly StreamEntry[]): LiveServer[] {
  const latest = new Map<string, LiveServer>();
  for (const entry of entries) {
    const server = parseHeartbeat(entry);
    if (!server) continue;
    const seen = latest.get(server.name);
    if (!seen || seen.heardAt < server.heardAt) latest.set(server.name, server);
  }
  return [...latest.values()].toSorted((a, b) => b.players - a.players || a.name.localeCompare(b.name));
}

/** Servers heard from in the last 90 seconds. Throws when Redis is not configured or down. */
export async function getLiveServers(): Promise<{ servers: LiveServer[]; now: number }> {
  await io();
  const now = Date.now();
  const entries = await (await redisClient()).xRevRange(HEARTBEAT_STREAM, "+", `${now - LIVE_WINDOW_MS}-0`, {
    COUNT: MAX_ENTRIES,
  });
  return { servers: latestPerServer(entries ?? []), now };
}
