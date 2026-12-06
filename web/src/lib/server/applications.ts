import "server-only";
import { randomUUID } from "node:crypto";
import { MongoServerError, type Db } from "mongodb";
import {
  CASES_APPLICATION_SUBMITTED_V1_ROUTE as ROUTE,
  type CasesApplicationSubmittedV1 as Application,
} from "../../../../protocol/typescript/cases-applications";
import type { Locale } from "@/i18n/config";
import { getGameDb } from "./db";
import { redisClient } from "./accounts";
import { rateLimit, sessionDb, type WebSession } from "./session";
import { RequestError } from "./security";

/* The bot opens the case or refuses it; the site only checks early, queues the event and
 * shows the status. Game data is read through the bot's views, never the collections. */

const DAY = 86_400_000;
const KEY = /^[a-z][a-z0-9_-]{0,31}$/;
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
const RFC3339 = /^\d{4}-\d{2}-\d{2}[Tt]\d{2}:\d{2}:\d{2}(\.\d+)?([Zz]|[+-]\d{2}:\d{2})$/;
const TIMEZONE = /^[A-Za-z][A-Za-z0-9_+-]*(\/[A-Za-z0-9_+-]+){0,2}$/;
const UNDELIVERED_AFTER = 10 * 60_000;
const ACTIVE = ["creating", "open", "taken"];
export const LANGUAGES = ["en", "ru", "uk", "be", "pl", "cs", "de", "es", "fr"] as const;

export type Position = {
  key: string;
  open: boolean;
  min_age: number;
  min_hours: number;
  min_days: number;
  min_guild_days: number;
  require_game_account: boolean;
  cooldown_days: number;
  scenarios: string[];
};
export type Check = { name: string; ok: boolean; hard: boolean; params?: Record<string, number> };
export type Status =
  | { state: "sent" | "undelivered"; submissionId: string; position: string }
  | { state: "refused"; reason: string; retryAt?: string }
  | {
      state: "review" | "interview" | "accepted" | "rejected" | "cancelled";
      number: number;
      position: string;
      reason?: string;
      text?: string;
      retryAt?: string;
    };
type Outbox = {
  _id: string;
  discordId: string;
  active?: true;
  unsent?: true; // the last XADD failed
  queuedAt?: Date; // the last XADD that worked, if it was a resend
  event: Application;
  createdAt: Date;
  expiresAt: Date;
};

// --- validation: every rule of the protocol schema, as the bot's parser checks it --------------

const length = (value: string) => [...value].length;
function text(value: unknown, max: number, min = 1): value is string {
  return typeof value === "string" && length(value) >= min && length(value) <= max;
}
const plain = (value: unknown): value is Record<string, unknown> =>
  !!value && typeof value === "object" && !Array.isArray(value);

const REQUIRED = [
  "messageType", "messageVersion", "submissionId", "discordId", "discordName", "locale",
  "position", "birthMonth", "languages", "timezone", "hoursPerWeek", "motivation",
  "scenarios", "rulesAccepted", "submittedAt",
];
const OPTIONAL = ["languagesOther", "experience", "mindustry", "playsOverMonth"];

/** The event, or a 400. The protocol fixtures (valid and invalid) pin every rule. */
export function parseApplication(value: unknown): Application {
  const ok = (() => {
    if (!plain(value)) return false;
    const v = value;
    if (Object.keys(v).some((k) => !REQUIRED.includes(k) && !OPTIONAL.includes(k))) return false;
    if (REQUIRED.some((k) => !(k in v))) return false;
    const { languages, scenarios } = v;
    return (
      v.messageType === ROUTE.messageType &&
      v.messageVersion === ROUTE.messageVersion &&
      typeof v.submissionId === "string" && UUID.test(v.submissionId) &&
      typeof v.discordId === "string" && /^[0-9]{17,20}$/.test(v.discordId) &&
      text(v.discordName, 64) &&
      ["en", "ru", "uk"].includes(v.locale as string) &&
      typeof v.position === "string" && KEY.test(v.position) &&
      typeof v.birthMonth === "string" && /^[0-9]{4}-(0[1-9]|1[0-2])$/.test(v.birthMonth) &&
      Array.isArray(languages) && languages.length <= 16 &&
      new Set(languages).size === languages.length &&
      languages.every((l) => typeof l === "string" && /^[a-z]{2,3}$/.test(l)) &&
      (v.languagesOther === undefined || text(v.languagesOther, 100)) &&
      (languages.length > 0 || v.languagesOther !== undefined) &&
      text(v.timezone, 64) && TIMEZONE.test(v.timezone as string) &&
      Number.isInteger(v.hoursPerWeek) && (v.hoursPerWeek as number) >= 1 && (v.hoursPerWeek as number) <= 168 &&
      text(v.motivation, 2000) &&
      (v.experience === undefined || text(v.experience, 1500)) &&
      (v.mindustry === undefined || text(v.mindustry, 1500)) &&
      plain(scenarios) && Object.keys(scenarios).length <= 8 &&
      Object.entries(scenarios).every(([k, a]) => KEY.test(k) && text(a, 1000)) &&
      v.rulesAccepted === true &&
      (v.playsOverMonth === undefined || typeof v.playsOverMonth === "boolean") &&
      typeof v.submittedAt === "string" && RFC3339.test(v.submittedAt) &&
      !Number.isNaN(Date.parse(v.submittedAt))
    );
  })();
  if (!ok) throw new RequestError(400, "invalid-application");
  return value as Application;
}

/** The event from what the form sent: the identity comes from the session, never the form. */
export function buildApplication(session: WebSession, input: unknown, now = new Date()): Application {
  if (!plain(input)) throw new RequestError(400, "invalid-application");
  const trimmed = (name: string) => {
    const value = input[name];
    return typeof value === "string" && value.trim() ? value.trim() : undefined;
  };
  const scenarios = plain(input.scenarios)
    ? Object.fromEntries(
        Object.entries(input.scenarios).map(([k, a]) => [k, typeof a === "string" ? a.trim() : a]),
      )
    : input.scenarios;
  const event = {
    messageType: ROUTE.messageType,
    messageVersion: ROUTE.messageVersion,
    submissionId: randomUUID(),
    discordId: session.discordId,
    discordName: [...session.username].slice(0, 64).join("") || session.discordId,
    locale: input.locale,
    position: input.position,
    birthMonth: input.birthMonth,
    languages: input.languages,
    languagesOther: trimmed("languagesOther"),
    timezone: input.timezone,
    hoursPerWeek: input.hoursPerWeek,
    motivation: trimmed("motivation"),
    experience: trimmed("experience"),
    mindustry: trimmed("mindustry"),
    scenarios,
    rulesAccepted: input.rulesAccepted,
    playsOverMonth: input.playsOverMonth,
    submittedAt: now.toISOString(),
  };
  return parseApplication(
    Object.fromEntries(Object.entries(event).filter(([, value]) => value !== undefined)),
  );
}

// --- settings and requirements -------------------------------------------------------------------

const number = (value: unknown, fallback: number) =>
  typeof value === "number" && Number.isFinite(value) ? value : fallback;

/** The bot's snapshot. ``enabled`` is false while the flow is off. */
export async function getApplicationSettings(db?: Db): Promise<{ enabled: boolean; positions: Position[] }> {
  const row = await (db ?? (await getGameDb()))
    .collection<{ _id: string; enabled?: unknown; positions?: unknown; overrides?: unknown }>("case_settings")
    .findOne({ _id: "applications" });
  // /applications open|close writes one override field each, atomically; the snapshot's copy can be stale.
  const overrides = plain(row?.overrides) ? row.overrides : {};
  const positions = (Array.isArray(row?.positions) ? row.positions : [])
    .filter((p): p is Record<string, unknown> => plain(p) && typeof p.key === "string" && KEY.test(p.key))
    .map((p) => ({
      key: p.key as string,
      open: typeof overrides[p.key as string] === "boolean" ? overrides[p.key as string] === true : p.open === true,
      min_age: number(p.min_age, 14),
      min_hours: number(p.min_hours, 0),
      min_days: number(p.min_days, 0),
      min_guild_days: number(p.min_guild_days, 0),
      require_game_account: p.require_game_account === true,
      cooldown_days: number(p.cooldown_days, 30),
      scenarios: Array.isArray(p.scenarios) ? p.scenarios.filter((s): s is string => typeof s === "string" && KEY.test(s)) : [],
    }));
  return { enabled: row?.enabled === true, positions };
}

/** Whole years at ``at``. Only year and month are known: in the birth month the birthday has not come yet. */
export function ageAt(birthMonth: string, at: Date): number {
  const [year, month] = birthMonth.split("-").map(Number);
  return at.getUTCFullYear() - year - (at.getUTCMonth() + 1 <= month ? 1 : 0);
}

const when = (value: unknown): Date | undefined =>
  value instanceof Date ? value : typeof value === "number" ? new Date(value) : undefined;

/** The same checks as the bot's, minus what only Discord knows (the server, days on it).
 * shortcut: bans are matched by uuid only, the bot also by the profiles' IPs, so an IP ban
 * shows here as clean and the bot refuses; fine for an early check. */
export async function requirements(
  discordId: string,
  position: Position,
  answers: { birthMonth?: string; playsOverMonth?: boolean } = {},
  now = new Date(),
  db?: Db,
): Promise<Check[]> {
  const game = db ?? (await getGameDb());
  const players = (
    await game
      .collection("players")
      .find({ discord_id: discordId }, { projection: { uuid: 1, total_play_time: 1, created_at: 1, _id: 0 } })
      .toArray()
  ).filter((p) => typeof p.uuid === "string" && !p.uuid.startsWith("merged:"));
  const uuids = players.map((p) => p.uuid as string);
  let inForce = 0,
    recentBans = 0;
  if (uuids.length) {
    // As the plugin reads it: no date, or not a date, is permanent.
    const unexpired = { $or: [{ expire_date: { $not: { $type: "date" } } }, { expire_date: { $gt: now } }] };
    for (const view of ["web_bans", "web_mutes"])
      inForce += await game.collection(view).countDocuments({ uuid: { $in: uuids }, ...unexpired });
    const cutoff = new Date(now.getTime() - 30 * DAY);
    // moderation_audit through the bot's view: BAN rows, without reasons or staff names.
    recentBans = await game.collection("web_ban_audit").countDocuments({
      "target.uuid": { $in: uuids },
      // An audit row has either field, never both.
      $or: [{ created_at_epoch_ms: { $gte: cutoff.getTime() } }, { occurred_at: { $gte: cutoff } }],
    });
  }
  const minutes = players.reduce((sum, p) => sum + number(p.total_play_time, 0), 0);
  const first = players.map((p) => when(p.created_at)).filter((d) => d && !Number.isNaN(d.getTime()))
    .reduce<Date | undefined>((a, b) => (!a || b! < a ? b : a), undefined);
  const days = first ? Math.floor((now.getTime() - first.getTime()) / DAY) : 0;
  const hard = position.require_game_account;
  const checks: Check[] = [
    { name: "account", ok: players.length > 0, hard },
    { name: "hours", ok: minutes >= position.min_hours * 60, hard, params: { hours: Math.round(minutes / 6) / 10, need: position.min_hours } },
    { name: "days", ok: days >= position.min_days, hard, params: { days, need: position.min_days } },
    { name: "punishments", ok: inForce === 0, hard, params: { count: inForce } },
    { name: "recent-ban", ok: recentBans === 0, hard, params: { count: recentBans } },
  ];
  if (answers.birthMonth)
    checks.unshift({ name: "age", ok: ageAt(answers.birthMonth, now) >= position.min_age, hard: true, params: { need: position.min_age } });
  // Asked only where a game account is required.
  if (hard && (answers.playsOverMonth !== undefined || answers.birthMonth))
    checks.push({ name: "month", ok: answers.playsOverMonth === true, hard });
  return checks;
}

// --- status ----------------------------------------------------------------------------------------

type CaseRow = {
  _id: number;
  status: string;
  created_at?: Date;
  closed_at?: Date;
  interview?: boolean;
  payload?: { position?: string; cooldown_days?: number };
  resolution?: { code?: string; reason_code?: string; reason_text?: string };
};
type RefusalRow = { _id: string; reason: string; retry_at?: Date | null; created_at: Date };

function fromCase(row: CaseRow): Status {
  const base = { number: row._id, position: String(row.payload?.position ?? "") };
  if (ACTIVE.includes(row.status))
    return { ...base, state: row.interview ? "interview" : "review" };
  const text = row.resolution?.reason_text || undefined;
  if (row.status === "resolved" && row.resolution?.code === "accepted")
    return { ...base, state: "accepted", ...(text ? { text } : {}) };
  // Only a rejection starts the pause, as in the bot.
  if (row.status !== "rejected") return { ...base, state: "cancelled" };
  const closed = when(row.closed_at);
  const retry = closed && new Date(closed.getTime() + number(row.payload?.cooldown_days, 30) * DAY);
  return {
    ...base,
    state: "rejected",
    reason: row.resolution?.reason_code ?? "other",
    ...(text ? { text } : {}),
    ...(retry ? { retryAt: retry.toISOString() } : {}),
  };
}

const fromRefusal = (row: RefusalRow): Status => ({
  state: "refused",
  reason: row.reason,
  ...(row.retry_at instanceof Date ? { retryAt: row.retry_at.toISOString() } : {}),
});

let outboxIndexes: Promise<unknown> | undefined;
/** Kept apart from sessionDb, so sign-in works without a grant on web_applications. */
async function outboxCollection(web?: Db) {
  const db = web ?? (await sessionDb());
  const outbox = db.collection<Outbox>("web_applications");
  outboxIndexes ??= Promise.all([
    outbox.createIndex({ expiresAt: 1 }, { expireAfterSeconds: 0 }),
    // One application in flight per Discord account.
    outbox.createIndex({ discordId: 1 }, { unique: true, partialFilterExpression: { active: true } }),
  ]).catch((error) => {
    outboxIndexes = undefined;
    throw error;
  });
  await outboxIndexes;
  return outbox;
}

/** The applicant's latest application: the one in flight, else the newer of the last case and the last refusal. */
export async function getStatus(discordId: string, now = new Date(), db?: Db, web?: Db): Promise<Status | null> {
  const game = db ?? (await getGameDb());
  const outbox = await outboxCollection(web);
  const cases = game.collection<CaseRow>("web_application_cases");
  const refusals = game.collection<RefusalRow>("case_refusals");
  const pending = await outbox.findOne({ discordId, active: true });
  if (pending) {
    const found = await cases.findOne({ "origin.submission_id": pending._id });
    const refused = found ? null : await refusals.findOne({ _id: `refused:${pending._id}` });
    if (found || refused) {
      await outbox.updateOne({ _id: pending._id }, { $unset: { active: "" } });
      if (found && ACTIVE.includes(found.status)) return fromCase(found);
      // Anything else goes through the checks below: a closed or refused one must not hide
      // another case under review or a pause.
    } else {
      const since = (pending.queuedAt ?? pending.createdAt).getTime();
      const late = pending.unsent || now.getTime() - since > UNDELIVERED_AFTER;
      return { state: late ? "undelivered" : "sent", submissionId: pending._id, position: pending.event.position };
    }
  }
  // An active case first: staff can reopen an older one after a newer one closed.
  const active = await cases.findOne({ "opener.discord_id": discordId, status: { $in: ACTIVE } });
  if (active) return fromCase(active);
  // The pause follows the latest rejection by closing time, as the bot counts it.
  const [rejected] = await cases.find({ "opener.discord_id": discordId, status: "rejected" }).sort({ closed_at: -1 }).limit(1).toArray();
  const paused = rejected ? fromCase(rejected) : null;
  if (paused && !canApply(paused, now)) return paused;
  const [last] = await cases.find({ "opener.discord_id": discordId }).sort({ created_at: -1 }).limit(1).toArray();
  const [refusal] = await refusals.find({ discord_id: discordId }).sort({ created_at: -1 }).limit(1).toArray();
  // A rejection shows as the one closed last: the pause comes from it alone, as in the bot.
  const current = last?.status === "rejected" ? paused : last ? fromCase(last) : null;
  // A newer refusal (say, "duplicate" from a second tab) must not hide a case under review or a pause.
  if (refusal && canApply(current, now) && (!last?.created_at || refusal.created_at > last.created_at))
    return fromRefusal(refusal);
  return current;
}

/** Whether a new application may be sent now, given the status. */
export function canApply(status: Status | null, now = new Date()): boolean {
  if (!status) return true;
  if (["sent", "undelivered", "review", "interview"].includes(status.state)) return false;
  // Only a rejection pauses, as in the bot. A refusal's date (days on the Discord server) is
  // advice for that position; another position may be open to the applicant already.
  return !(status.state === "rejected" && status.retryAt && Date.parse(status.retryAt) > now.getTime());
}

// --- sending ---------------------------------------------------------------------------------------

async function publish(event: Application): Promise<void> {
  const now = Date.now();
  await (await redisClient()).xAdd(
    ROUTE.stream,
    "*",
    {
      schema_version: "1",
      event_type: ROUTE.messageType,
      event_id: randomUUID(),
      idempotency_key: `web.application:${event.submissionId}`,
      producer: "web",
      created_at: String(now),
      expires_at: String(now + ROUTE.ttlMs),
      payload_json: JSON.stringify(event),
    },
    { TRIM: { strategy: "MAXLEN", strategyModifier: "~", threshold: 50_000 } },
  );
}

export type SubmitResult = { submissionId: string } | { error: "requirements"; checks: Check[] };

/** Checks everything the bot will check again, stores the application, then queues it. */
export async function submitApplication(session: WebSession, input: unknown, lang: Locale): Promise<SubmitResult> {
  const event = buildApplication(session, plain(input) ? { ...input, locale: lang } : input);
  const settings = await getApplicationSettings();
  const position = settings.positions.find((p) => p.key === event.position);
  if (!settings.enabled || !position?.open) throw new RequestError(409, "applications-closed");
  const keys = Object.keys(event.scenarios);
  if (keys.length !== position.scenarios.length || !position.scenarios.every((k) => keys.includes(k)))
    throw new RequestError(409, "applications-outdated");
  if (!canApply(await getStatus(session.discordId))) throw new RequestError(409, "applications-busy");
  const checks = await requirements(session.discordId, position, event);
  if (checks.some((c) => c.hard && !c.ok)) return { error: "requirements", checks };
  await rateLimit("apply", session.discordId, 3, 86_400);
  const now = new Date();
  try {
    await (await outboxCollection()).insertOne({
      _id: event.submissionId,
      discordId: session.discordId,
      active: true,
      event,
      createdAt: now,
      expiresAt: new Date(now.getTime() + 30 * DAY),
    });
  } catch (error) {
    // Another tab sent one first.
    if (error instanceof MongoServerError && error.code === 11000) throw new RequestError(409, "applications-busy");
    throw error;
  }
  try {
    await publish(event);
  } catch (error) {
    // Stored already: the status page shows it, and offers to send it again.
    console.error("Application queued without Redis", error);
    await (await outboxCollection())
      .updateOne({ _id: event.submissionId }, { $set: { unsent: true } })
      .catch(() => {}); // then it shows as undelivered after ten minutes
  }
  return { submissionId: event.submissionId };
}

/** Queues the same application again. The bot ignores a submission it has already handled. */
export async function resendApplication(session: WebSession, submissionId: unknown): Promise<void> {
  if (typeof submissionId !== "string" || !UUID.test(submissionId)) throw new RequestError(400, "invalid-application");
  const row = await (await outboxCollection())
    .findOne({ _id: submissionId, discordId: session.discordId, active: true });
  if (!row) throw new RequestError(404, "applications-not-found");
  await rateLimit("apply-resend", session.discordId, 5);
  await publish(row.event);
  await outboxCollection()
    .then((outbox) => outbox.updateOne({ _id: row._id }, { $set: { queuedAt: new Date() }, $unset: { unsent: "" } }))
    .catch(() => {}); // the resend went out; the bot ignores a second copy
}
