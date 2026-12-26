import { afterEach, describe, expect, spyOn, test } from "bun:test";
import { renderToStaticMarkup } from "react-dom/server";
import { GET } from "../src/app/api/servers/route";
import { ServerBoard } from "../src/components/server-board";
import { locales } from "../src/i18n/config";
import { communityCopy } from "../src/i18n/community";
import { ratingCopy } from "../src/i18n/rating";
import { uiCopy } from "../src/i18n/ui";
import { afterRequest, firstView, type LiveServers, NewestList } from "../src/lib/live-servers";
import * as redis from "../src/lib/server/redis";

let restore = () => {};
afterEach(() => {
  restore();
  restore = () => {};
});

/** Redis as the route sees it: it answers with these heartbeats, or fails with this error. */
function mockRedis(answer: Record<string, unknown>[] | Error) {
  const id = `${Date.now() - 5_000}-0`;
  const xRevRange = async () => {
    if (answer instanceof Error) throw answer;
    return answer.map((beat) => ({
      id,
      message: { payload_json: JSON.stringify({ messageType: "server.heartbeat", messageVersion: 1, ...beat }) },
    }));
  };
  const client = spyOn(redis, "redisClient").mockResolvedValue({ xRevRange } as unknown as Awaited<ReturnType<typeof redis.redisClient>>);
  restore = () => client.mockRestore();
}

const list = (now: number, ...names: string[]): LiveServers => ({
  now,
  servers: names.map((name) => ({
    name, description: null, players: 3, maxPlayers: 12, map: "Ring", wave: 4, mode: "pvp", tps: 60, version: "146", heardAt: now - 5_000,
  })),
});

describe("/api/servers", () => {
  test("answers with what the page shows of a server and nothing else", async () => {
    mockRedis([{ serverName: "mini-pvp", players: 3, maxPlayers: 12, version: "146", host: "10.0.0.5", port: 6567, discordChannelId: 1234 }]);
    const response = await GET();
    expect(response.status).toBe(200);
    expect(response.headers.get("cache-control")).toBe("no-store");
    const body = await response.json();
    expect(Object.keys(body).toSorted()).toEqual(["now", "servers"]);
    expect(body.servers).toHaveLength(1);
    expect(Object.keys(body.servers[0]).toSorted()).toEqual(
      ["description", "heardAt", "map", "maxPlayers", "mode", "name", "players", "tps", "version", "wave"],
    );
  });

  test("no live server is an empty list, not an error", async () => {
    mockRedis([]);
    const response = await GET();
    expect(response.status).toBe(200);
    expect((await response.json()).servers).toEqual([]);
  });

  test("an unreadable list is a 503 that is not cached and says nothing about the cause", async () => {
    mockRedis(new Error("redis://secret"));
    const response = await GET();
    expect(response.status).toBe(503);
    expect(response.headers.get("cache-control")).toBe("no-store");
    expect(await response.text()).not.toContain("secret");
  });
});

describe("the view after a request", () => {
  const hexed = list(1_000, "hexed");
  const first = firstView(hexed);

  test("a list replaces the one on the page, a server that left included", () => {
    const next = list(2_000, "attack");
    expect(afterRequest(first, hexed, 1, next)).toEqual({ live: next, stale: false, turn: 1, initial: hexed });
  });

  test("an unreadable list takes the old one off the page, and the next answer brings it back", () => {
    const down = afterRequest(first, hexed, 1, null);
    expect(down).toEqual({ live: null, stale: false, turn: 1, initial: hexed });
    expect(afterRequest(down, hexed, 2, hexed)).toEqual({ live: hexed, stale: false, turn: 2, initial: hexed });
  });

  test("no answer keeps the old list and marks it until one arrives", () => {
    const lost = afterRequest(first, hexed, 1, undefined);
    expect(lost).toEqual({ live: hexed, stale: true, turn: 1, initial: hexed });
    expect(afterRequest(lost, hexed, 2, list(3_000, "hexed")).stale).toBe(false);
  });

  test("a late answer or a late failure never replaces a newer answer", () => {
    const newer = afterRequest(first, hexed, 2, list(2_000, "attack"));
    for (const late of [list(1_500, "hexed"), null, undefined]) expect(afterRequest(newer, hexed, 1, late)).toBe(newer);
  });

  test("a request made before the visitor left changes nothing on the page they came back to", () => {
    const back = firstView(list(5_000, "attack"));
    for (const late of [list(4_000, "hexed"), null, undefined]) expect(afterRequest(back, hexed, 5, late)).toBe(back);
  });
});

test("only a list this tab has not had before is as new as the page that brings it", () => {
  const newest = new NewestList();
  const initial = list(1_000, "hexed");
  expect(newest.add(initial)).toBe(true);
  // Back soon after: the same list again. After some rounds: one older than the newest.
  expect(newest.add(initial)).toBe(false);
  expect(newest.add(list(9_000, "hexed"))).toBe(true);
  expect(newest.add(initial)).toBe(false);
  expect(newest.add(null)).toBe(false);
  expect(newest.add(list(10_000, "hexed"))).toBe(true);
});

test.each([...locales])("without a readable list the %s page says so and still keeps itself current", (lang) => {
  const html = renderToStaticMarkup(<ServerBoard lang={lang} initial={null} />);
  expect(html).toContain(communityCopy(lang).unavailable);
  expect(html).toContain(uiCopy(lang).liveNow);
  expect(html).not.toContain(ratingCopy(lang).playersNow);
});

test("the first list is in the server's HTML, with its total", () => {
  const html = renderToStaticMarkup(<ServerBoard lang="en" initial={list(10_000, "mini-pvp", "hexed")} />);
  expect(html.match(/cx-server-body/g)).toHaveLength(2);
  expect(html).toContain(ratingCopy("en").playersNow);
  expect(html).toContain(ratingCopy("en").heard(5));
  expect(html).toContain("cx-loud-num\"><span class=\"cx-live-num\"><span>6<");
  expect(html).not.toContain(ratingCopy("en").serversStale);
});
