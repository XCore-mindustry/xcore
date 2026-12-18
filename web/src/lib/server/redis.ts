import "server-only";
import { createClient } from "redis";
import { RequestError } from "./security";

/**
 * The one Redis connection the website shares: account linking, applications and the live
 * server list. Without REDIS_URL every caller gets a 503 and shows its own "unavailable" state.
 */
let redisConnection: ReturnType<typeof connectRedis> | undefined;
async function connectRedis() {
  if (!process.env.REDIS_URL)
    throw new RequestError(503, "linking-unavailable");
  const client = createClient({
    url: process.env.REDIS_URL,
    disableOfflineQueue: true,
    commandOptions: { timeout: 2_000 },
    socket: { connectTimeout: 2_000, reconnectStrategy: false },
  });
  client.on("error", () => {});
  await client.connect();
  return client;
}

export async function redisClient() {
  redisConnection ??= connectRedis().catch((error) => {
    redisConnection = undefined;
    throw error;
  });
  const client = await redisConnection;
  if (!client.isReady) {
    redisConnection = undefined;
    return redisClient();
  }
  return client;
}
