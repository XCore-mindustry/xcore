import { describe, expect, it } from "bun:test";

const { latestPerServer, parseHeartbeat } = await import("../src/lib/server/servers");

const beat = (id: string, payload: Record<string, unknown>) => ({
  id,
  message: {
    payload_json: JSON.stringify({
      messageType: "server.heartbeat",
      messageVersion: 1,
      discordChannelId: 1234,
      players: 3,
      maxPlayers: 12,
      version: "146",
      host: "10.0.0.5",
      port: 6567,
      ...payload,
    }),
  },
});

describe("parseHeartbeat", () => {
  it("keeps what a player needs and drops the address and the Discord channel", () => {
    const server = parseHeartbeat(beat("1700000000000-0", { serverName: "mini-pvp", map: "[accent]Ring", wave: 4, mode: "pvp", tps: 60 }));
    expect(server).toEqual({
      name: "mini-pvp",
      description: null,
      players: 3,
      maxPlayers: 12,
      map: "[accent]Ring",
      wave: 4,
      mode: "pvp",
      tps: 60,
      version: "146",
      heardAt: 1700000000000,
    });
    expect(JSON.stringify(server)).not.toContain("10.0.0.5");
    expect(JSON.stringify(server)).not.toContain("6567");
    expect(JSON.stringify(server)).not.toContain("1234");
  });

  it("treats the plugin's '-' as no map", () => {
    expect(parseHeartbeat(beat("1-0", { serverName: "a", map: "-" }))?.map).toBeNull();
  });

  it("rejects other messages, other versions, broken JSON and missing counts", () => {
    expect(parseHeartbeat(beat("1-0", { serverName: "a", messageVersion: 2 }))).toBeNull();
    expect(parseHeartbeat(beat("1-0", { serverName: "a", messageType: "server.action" }))).toBeNull();
    expect(parseHeartbeat(beat("1-0", { serverName: "a", players: -1 }))).toBeNull();
    expect(parseHeartbeat(beat("1-0", { serverName: "" }))).toBeNull();
    expect(parseHeartbeat({ id: "1-0", message: { payload_json: "{" } })).toBeNull();
    expect(parseHeartbeat({ id: "1-0", message: {} })).toBeNull();
  });
});

describe("latestPerServer", () => {
  it("keeps each server's newest heartbeat and puts the busiest first", () => {
    const servers = latestPerServer([
      beat("3000-0", { serverName: "hexed", players: 2 }),
      beat("1000-0", { serverName: "mini-pvp", players: 9 }),
      beat("2000-0", { serverName: "mini-pvp", players: 5 }),
      beat("2500-0", { serverName: "attack", players: 5 }),
    ]);
    expect(servers.map((s) => [s.name, s.players])).toEqual([
      ["attack", 5],
      ["mini-pvp", 5],
      ["hexed", 2],
    ]);
  });
});
