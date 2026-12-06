import { afterAll, beforeAll, describe, expect, test } from "bun:test";
import { createClient } from "redis";
import { getGameDb } from "../src/lib/server/db";
import { createSession, sessionDb, type WebSession } from "../src/lib/server/session";
import {
  canApply,
  getStatus,
  requirements,
  resendApplication,
  submitApplication,
  type Position,
} from "../src/lib/server/applications";

const DISCORD_ID = "412345678901234567";
const STREAM = "xcore:evt:cases:application";
const DAY = 86_400_000;
// The views the bot creates (WEB_VIEWS in services/discord-bot/.../cases/store.py).
const VIEWS: Record<string, [string, object[]]> = {
  web_application_cases: ["cases", [
    { $match: { kind: "application" } },
    { $project: {
      status: 1, created_at: 1, closed_at: 1, "origin.submission_id": 1, "opener.discord_id": 1,
      "payload.position": 1, "payload.cooldown_days": 1,
      interview: { $eq: [{ $type: "$payload.interview" }, "object"] },
      "resolution.code": 1, "resolution.reason_code": 1, "resolution.reason_text": 1,
    } },
  ]],
  web_bans: ["bans", [{ $project: { uuid: 1, expire_date: 1 } }]],
  web_mutes: ["mutes", [{ $project: { uuid: 1, expire_date: 1 } }]],
  web_ban_audit: ["moderation_audit", [
    { $match: { action: "BAN" } },
    { $project: { "target.uuid": 1, created_at_epoch_ms: 1, occurred_at: 1 } },
  ]],
};
const position: Position = {
  key: "game_moderator", open: true, min_age: 14, min_hours: 12, min_days: 7, min_guild_days: 0,
  require_game_account: true, cooldown_days: 30, scenarios: ["grief"],
};
const form = {
  position: "game_moderator", birthMonth: "2008-01", languages: ["uk"], timezone: "Europe/Kyiv",
  hoursPerWeek: 6, motivation: "I want to help", scenarios: { grief: "Check logs, then ban" },
  rulesAccepted: true, playsOverMonth: true,
};

describe.skipIf(process.env.XCORE_WEB_INTEGRATION !== "1")("staff applications on real Mongo and Redis", () => {
  const redis = createClient({ url: process.env.REDIS_URL, socket: { reconnectStrategy: false } });
  let session: WebSession;

  beforeAll(async () => {
    expect(process.env.MONGO_DB_NAME).toMatch(/^xcore_web_test_/);
    expect(process.env.WEB_MONGO_DB_NAME).toMatch(/^xcore_web_test_/);
    const game = await getGameDb();
    for (const name of ["players", "bans", "mutes", "moderation_audit", "cases", "case_settings", "case_refusals"])
      await game.collection(name).deleteMany({});
    for (const [name, [viewOn, pipeline]] of Object.entries(VIEWS)) {
      await game.collection(name).drop().catch(() => {});
      await game.command({ create: name, viewOn, pipeline });
    }
    const now = Date.now();
    await game.collection("players").insertMany([
      { uuid: "applicant-uuid", pid: 7, discord_id: DISCORD_ID, total_play_time: 800, created_at: new Date(now - 30 * DAY) },
      { uuid: "merged:old", pid: 8, discord_id: DISCORD_ID, total_play_time: 10_000, created_at: new Date(now - 900 * DAY) },
    ]);
    await game.collection("bans").insertOne({ uuid: "applicant-uuid", ip: "203.0.113.1", expire_date: new Date(now - DAY) });
    await game.collection("case_settings").insertOne({ _id: "applications" as never, enabled: true, positions: [position] });
    await (await sessionDb()).collection("web_applications").deleteMany({});
    await (await sessionDb()).collection("web_rate_limits").deleteMany({});
    await redis.connect();
    await redis.del(STREAM);
    session = (await createSession(DISCORD_ID, "applicant")).session;
  });
  afterAll(async () => {
    if (redis.isOpen) await redis.close();
  });

  test("requirements read the views: an expired ban passes, merged profiles do not count", async () => {
    const checks = await requirements(DISCORD_ID, position);
    expect(checks.every((c) => c.ok)).toBe(true);
    expect(checks.find((c) => c.name === "hours")?.params).toEqual({ hours: 13.3, need: 12 });
    const game = await getGameDb();
    await game.collection("mutes").insertOne({ uuid: "applicant-uuid", expire_date: null });
    expect((await requirements(DISCORD_ID, position)).find((c) => c.name === "punishments")).toMatchObject({ ok: false, params: { count: 1 } });
    await game.collection("mutes").deleteMany({});
    await game.collection("moderation_audit").insertMany([
      { action: "BAN", target: { uuid: "applicant-uuid" }, created_at_epoch_ms: Date.now() - 10 * DAY },
      { action: "BAN", target: { uuid: "applicant-uuid" }, occurred_at: new Date(Date.now() - 40 * DAY) },
      { action: "MUTE", target: { uuid: "applicant-uuid" }, created_at_epoch_ms: Date.now() },
    ]);
    expect((await requirements(DISCORD_ID, position)).find((c) => c.name === "recent-ban")).toMatchObject({ ok: false, params: { count: 1 } });
    await game.collection("moderation_audit").deleteMany({});
  });

  test("a check that fails or a closed position stores nothing", async () => {
    const game = await getGameDb();
    const outbox = (await sessionDb()).collection("web_applications");
    const before = await outbox.countDocuments();
    await expect(submitApplication(session, { ...form, birthMonth: `${new Date().getUTCFullYear() - 13}-01` }, "uk"))
      .resolves.toMatchObject({ error: "requirements" });
    await game.collection("case_settings").updateOne({ _id: "applications" as never }, { $set: { enabled: false } });
    await expect(submitApplication(session, form, "uk")).rejects.toThrow("applications-closed");
    // A close the snapshot missed still counts.
    await game.collection("case_settings").updateOne({ _id: "applications" as never }, { $set: { enabled: true, "overrides.game_moderator": false } });
    await expect(submitApplication(session, form, "uk")).rejects.toThrow("applications-closed");
    await game.collection("case_settings").updateOne({ _id: "applications" as never }, { $unset: { overrides: "" } });
    expect(await outbox.countDocuments()).toBe(before);
  });

  test("an application is stored, queued once, shown, and resent with the same id", async () => {
    const sent = await submitApplication(session, form, "uk");
    if (!("submissionId" in sent)) throw new Error("refused");
    const [entry] = (await redis.xRange(STREAM, "-", "+")) ?? [];
    expect(entry.message).toMatchObject({ event_type: "cases.application.submitted", producer: "web" });
    const event = JSON.parse(entry.message.payload_json);
    expect(event).toMatchObject({ submissionId: sent.submissionId, discordId: DISCORD_ID, locale: "uk", position: "game_moderator" });
    expect(Number(entry.message.expires_at) - Number(entry.message.created_at)).toBe(7 * DAY);

    await expect(submitApplication(session, form, "uk")).rejects.toThrow("applications-busy");
    expect(await getStatus(DISCORD_ID)).toMatchObject({ state: "sent", submissionId: sent.submissionId });
    expect(await getStatus(DISCORD_ID, new Date(Date.now() + 11 * 60_000))).toMatchObject({ state: "undelivered" });

    // Old enough that only queuedAt keeps it "sent" after the resend.
    await (await sessionDb()).collection("web_applications").updateOne(
      { _id: sent.submissionId as never }, { $set: { createdAt: new Date(Date.now() - 60 * 60_000) } },
    );
    const other = (await createSession("512345678901234567", "someone")).session;
    await expect(resendApplication(other, sent.submissionId)).rejects.toThrow("applications-not-found");
    await resendApplication(session, sent.submissionId);
    // A resend restarts the wait before "not delivered".
    expect(await getStatus(DISCORD_ID)).toMatchObject({ state: "sent" });
    const entries = (await redis.xRange(STREAM, "-", "+")) ?? [];
    expect(entries).toHaveLength(2);
    expect(JSON.parse(entries[1].message.payload_json)).toEqual(event);
  });

  test("the status follows the case through the view, without staff-only fields", async () => {
    const game = await getGameDb();
    const outbox = (await sessionDb()).collection("web_applications");
    const pending = await outbox.findOne({ discordId: DISCORD_ID, active: true });
    const now = new Date();
    await game.collection("cases").insertOne({
      _id: 4100 as never, kind: "application", status: "open", created_at: now,
      origin: { source: "web", submission_id: pending!._id, locale: "uk" },
      opener: { discord_id: DISCORD_ID, discord_name: "applicant" },
      assignee: { discord_id: "1", discord_name: "staff" },
      payload: { position: "game_moderator", cooldown_days: 30, motivation: "secret", votes: [{ by: "1", vote: "no" }] },
    });
    expect(await getStatus(DISCORD_ID)).toEqual({ state: "review", number: 4100, position: "game_moderator" });
    expect((await outbox.findOne({ _id: pending!._id }))?.active).toBeUndefined();
    const row = await game.collection("web_application_cases").findOne({ _id: 4100 as never });
    expect(row).not.toHaveProperty("assignee");
    expect(row?.payload).toEqual({ position: "game_moderator", cooldown_days: 30 });

    await game.collection("cases").updateOne({ _id: 4100 as never }, { $set: { status: "taken", "payload.interview": { discord_id: "1" } } });
    expect(await getStatus(DISCORD_ID)).toMatchObject({ state: "interview" });

    const closed = new Date(now.getTime() - DAY);
    await game.collection("cases").updateOne({ _id: 4100 as never }, {
      $set: { status: "rejected", closed_at: closed, resolution: { code: "rejected", reason_code: "answers", reason_text: "Try again", by_name: "staff" } },
    });
    expect(await getStatus(DISCORD_ID)).toEqual({
      state: "rejected", number: 4100, position: "game_moderator", reason: "answers", text: "Try again",
      retryAt: new Date(closed.getTime() + 30 * DAY).toISOString(),
    });
    await expect(submitApplication(session, form, "uk")).rejects.toThrow("applications-busy");
  });

  test("a newer refusal does not hide a case under review", async () => {
    const game = await getGameDb();
    await game.collection("cases").updateOne({ _id: 4100 as never }, { $set: { status: "open" }, $unset: { closed_at: "", resolution: "" } });
    await game.collection("case_refusals").insertOne({
      _id: "refused:dup" as never, discord_id: DISCORD_ID, reason: "duplicate", cooldown: false, retry_at: null, created_at: new Date(Date.now() + 1_000),
    });
    expect(await getStatus(DISCORD_ID)).toMatchObject({ state: "interview", number: 4100 });
    // The same when the refused one is the application still marked in flight.
    const outbox = (await sessionDb()).collection("web_applications");
    await outbox.insertOne({ _id: "dup" as never, discordId: DISCORD_ID, active: true, event: {}, createdAt: new Date(), expiresAt: new Date(Date.now() + DAY) });
    expect(await getStatus(DISCORD_ID)).toMatchObject({ state: "interview", number: 4100 });
    expect((await outbox.findOne({ _id: "dup" as never }))?.active).toBeUndefined();
    await game.collection("case_refusals").deleteMany({});
    await game.collection("cases").updateOne({ _id: 4100 as never }, { $set: { status: "cancelled" } });
  });

  test("a refusal newer than the last case is what the applicant sees", async () => {
    const game = await getGameDb();
    await game.collection("case_refusals").insertOne({
      _id: "refused:x" as never, discord_id: DISCORD_ID, reason: "blocked", cooldown: false, retry_at: null, created_at: new Date(),
    });
    expect(await getStatus(DISCORD_ID)).toEqual({ state: "refused", reason: "blocked" });
  });

  test("an older case reopened by staff keeps its pause and stays visible", async () => {
    const game = await getGameDb();
    const now = new Date();
    await game.collection("case_refusals").deleteMany({});
    await game.collection("cases").insertOne({
      _id: 4200 as never, kind: "application", status: "cancelled", created_at: now,
      origin: { source: "web", submission_id: "later", locale: "uk" }, opener: { discord_id: DISCORD_ID },
      payload: { position: "game_moderator" },
    });
    // 4100 (older) reopened and rejected again after 4200 was cancelled.
    await game.collection("cases").updateOne({ _id: 4100 as never }, {
      $set: { status: "rejected", closed_at: now, resolution: { code: "rejected", reason_code: "answers" } },
    });
    expect(await getStatus(DISCORD_ID)).toMatchObject({ state: "rejected", number: 4100 });
    // The newer one rejected earlier with a long pause, the older one rejected last with none:
    // the bot counts the last one, so a new application is allowed.
    await game.collection("cases").updateOne({ _id: 4200 as never }, {
      $set: { status: "rejected", closed_at: new Date(now.getTime() - DAY), "payload.cooldown_days": 30, resolution: { code: "rejected", reason_code: "answers" } },
    });
    await game.collection("cases").updateOne({ _id: 4100 as never }, { $set: { "payload.cooldown_days": 0 } });
    const status = await getStatus(DISCORD_ID, new Date(now.getTime() + 1_000));
    expect(status).toMatchObject({ state: "rejected", number: 4100 });
    expect(canApply(status, new Date(now.getTime() + 1_000))).toBe(true);
    // Reopened and under review while the cancelled one is still marked in flight.
    await game.collection("cases").updateOne({ _id: 4100 as never }, { $set: { status: "open" }, $unset: { closed_at: "", resolution: "" } });
    await (await sessionDb()).collection("web_applications").insertOne({
      _id: "later" as never, discordId: DISCORD_ID, active: true, event: {}, createdAt: now, expiresAt: new Date(now.getTime() + DAY),
    });
    expect(await getStatus(DISCORD_ID)).toMatchObject({ number: 4100, state: "interview" });
  });
});
