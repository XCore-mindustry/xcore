import { afterEach, describe, expect, spyOn, test } from "bun:test";
import { readdirSync, readFileSync } from "node:fs";
import { join } from "node:path";
import { NextRequest } from "next/server";
import { POST } from "../src/app/api/applications/route";
import * as applications from "../src/lib/server/applications";
import * as sessions from "../src/lib/server/session";

const { ageAt, buildApplication, canApply, parseApplication } = applications;
const FIXTURES = join(import.meta.dir, "../../protocol/fixtures");
const fixtures = (kind: "valid" | "invalid") =>
  readdirSync(join(FIXTURES, kind, "cases"))
    .filter((f) => f.startsWith("cases.application.submitted.v1"))
    .map((f) => [f, JSON.parse(readFileSync(join(FIXTURES, kind, "cases", f), "utf8"))] as const);

const session: sessions.WebSession = {
  _id: "hashed",
  discordId: "412345678901234567",
  username: "applicant",
  csrf: "csrf-token",
  createdAt: new Date(),
  expiresAt: new Date(Date.now() + 60_000),
};
const origin = "https://xcore.example";
const restore: (() => void)[] = [];
const webOrigin = process.env.WEB_ORIGIN;
afterEach(() => {
  for (const r of restore.splice(0)) r();
  if (webOrigin === undefined) delete process.env.WEB_ORIGIN;
  else process.env.WEB_ORIGIN = webOrigin;
});

describe("the protocol's rules", () => {
  test.each(fixtures("valid"))("%s is accepted", (_, payload) => {
    expect(parseApplication(payload)).toEqual(payload);
  });
  test.each(fixtures("invalid"))("%s is rejected", (_, payload) => {
    expect(() => parseApplication(payload)).toThrow("invalid-application");
  });
});

describe("building the event from the form", () => {
  const form = {
    position: "game_moderator",
    birthMonth: "2009-04",
    languages: ["ru"],
    languagesOther: "  ",
    timezone: "Europe/Kyiv",
    hoursPerWeek: 10,
    motivation: "  I like the server  ",
    experience: "",
    scenarios: { grief: " ban " },
    rulesAccepted: true,
    locale: "ru",
    discordId: "999999999999999999",
  };

  test("the identity comes from the session and blank answers are left out", () => {
    const event = buildApplication(session, form);
    expect(event.discordId).toBe(session.discordId);
    expect(event.discordName).toBe("applicant");
    expect(event.motivation).toBe("I like the server");
    expect(event.scenarios).toEqual({ grief: "ban" });
    expect("experience" in event).toBe(false);
    expect("languagesOther" in event).toBe(false);
  });

  test("a missing answer is refused", () => {
    expect(() => buildApplication(session, { ...form, motivation: " " })).toThrow("invalid-application");
  });
});

test("age counts the birth month as not yet reached", () => {
  expect(ageAt("2010-12", new Date("2024-12-31T00:00:00Z"))).toBe(13);
  expect(ageAt("2010-11", new Date("2024-12-01T00:00:00Z"))).toBe(14);
});

test("a new application waits for the one in flight and for the pause", () => {
  const now = new Date("2026-12-05T00:00:00Z");
  expect(canApply(null, now)).toBe(true);
  expect(canApply({ state: "review", number: 1, position: "p" }, now)).toBe(false);
  expect(canApply({ state: "undelivered", submissionId: "x", position: "p" }, now)).toBe(false);
  expect(canApply({ state: "rejected", number: 1, position: "p", retryAt: "2026-12-06T00:00:00Z" }, now)).toBe(false);
  expect(canApply({ state: "rejected", number: 1, position: "p", retryAt: "2026-12-04T00:00:00Z" }, now)).toBe(true);
  expect(canApply({ state: "cancelled", number: 1, position: "p" }, now)).toBe(true);
  // A refusal's date belongs to that position only.
  expect(canApply({ state: "refused", reason: "requirements", retryAt: "2026-12-20T00:00:00Z" }, now)).toBe(true);
});

describe("POST /api/applications", () => {
  const request = (body: string, headers: HeadersInit = { origin }) =>
    new NextRequest(`${origin}/api/applications`, { method: "POST", headers, body });

  function signedIn() {
    process.env.WEB_ORIGIN = origin;
    const read = spyOn(sessions, "requireSession").mockResolvedValue(session);
    const submit = spyOn(applications, "submitApplication").mockResolvedValue({ submissionId: "s" });
    const resend = spyOn(applications, "resendApplication").mockResolvedValue();
    restore.push(() => read.mockRestore(), () => submit.mockRestore(), () => resend.mockRestore());
    return { submit, resend };
  }

  test("another origin is refused before anything is read", async () => {
    const { submit } = signedIn();
    const response = await POST(request("{}", { origin: "https://evil.example" }));
    expect(response.status).toBe(403);
    expect(submit).not.toHaveBeenCalled();
  });

  test("unparsable JSON is a 400", async () => {
    signedIn();
    const response = await POST(request("{"));
    expect(response.status).toBe(400);
    expect(await response.json()).toEqual({ error: "invalid-application" });
  });

  test("a body over the limit is refused without being parsed", async () => {
    const { submit } = signedIn();
    const response = await POST(request(JSON.stringify({ csrf: session.csrf, application: { motivation: "x".repeat(200_000) } })));
    expect(response.status).toBe(413);
    expect(submit).not.toHaveBeenCalled();
  });

  test("a wrong CSRF token is refused", async () => {
    const { submit } = signedIn();
    const response = await POST(request(JSON.stringify({ csrf: "other", application: {} })));
    expect(response.status).toBe(403);
    expect(submit).not.toHaveBeenCalled();
  });

  test("an application goes to the session's account in the page's language", async () => {
    const { submit } = signedIn();
    const response = await POST(request(JSON.stringify({ csrf: session.csrf, lang: "uk", application: { a: 1 } })));
    expect(response.status).toBe(200);
    expect(submit).toHaveBeenCalledWith(session, { a: 1 }, "uk");
  });

  test("unmet requirements come back with the checks", async () => {
    const { submit } = signedIn();
    const checks = [{ name: "hours", ok: false, hard: true }];
    submit.mockResolvedValue({ error: "requirements", checks });
    const response = await POST(request(JSON.stringify({ csrf: session.csrf, application: {} })));
    expect(response.status).toBe(422);
    expect(await response.json()).toEqual({ error: "requirements", checks });
  });

  test("resend takes the submission id", async () => {
    const { resend, submit } = signedIn();
    const response = await POST(request(JSON.stringify({ csrf: session.csrf, resend: "id" })));
    expect(response.status).toBe(200);
    expect(resend).toHaveBeenCalledWith(session, "id");
    expect(submit).not.toHaveBeenCalled();
  });
});
