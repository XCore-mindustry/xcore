import { NextRequest, NextResponse } from "next/server";
import { resendApplication, submitApplication } from "@/lib/server/applications";
import { requireSession } from "@/lib/server/session";
import { assertCsrf, assertSameOrigin, localeOf, publicError, RequestError } from "@/lib/server/security";

const headers = { "Cache-Control": "no-store" };

export async function POST(request: NextRequest) {
  try {
    assertSameOrigin(request);
    let body: Record<string, unknown>;
    try {
      body = await request.json();
    } catch {
      throw new RequestError(400, "invalid-application");
    }
    if (!body || typeof body !== "object") throw new RequestError(400, "invalid-application");
    const session = await requireSession();
    assertCsrf(body.csrf, session.csrf);
    if (body.resend !== undefined) {
      await resendApplication(session, body.resend);
      return NextResponse.json({ ok: true }, { headers });
    }
    const result = await submitApplication(session, body.application, localeOf(String(body.lang)));
    return NextResponse.json("error" in result ? result : { ok: true }, {
      status: "error" in result ? 422 : 200,
      headers,
    });
  } catch (error) {
    const { status, code } = publicError(error);
    return NextResponse.json({ error: code }, { status, headers });
  }
}
