import { NextRequest, NextResponse } from "next/server";
import { resendApplication, submitApplication } from "@/lib/server/applications";
import { requireSession } from "@/lib/server/session";
import { assertCsrf, assertSameOrigin, localeOf, publicError, RequestError } from "@/lib/server/security";

const headers = { "Cache-Control": "no-store" };
// The longest valid application, every character 4 bytes in UTF-8 and escaped, stays well below.
const MAX_BYTES = 128 * 1024;

/** The body as JSON, read no further than MAX_BYTES. */
async function readJson(request: NextRequest): Promise<unknown> {
  if (Number(request.headers.get("content-length") ?? 0) > MAX_BYTES) throw new RequestError(413, "invalid-application");
  const reader = request.body?.getReader();
  const chunks: Uint8Array[] = [];
  let size = 0;
  for (let part = await reader?.read(); part && !part.done; part = await reader!.read()) {
    size += part.value.byteLength;
    if (size > MAX_BYTES) {
      await reader!.cancel();
      throw new RequestError(413, "invalid-application");
    }
    chunks.push(part.value);
  }
  try {
    return JSON.parse(Buffer.concat(chunks).toString("utf8"));
  } catch {
    throw new RequestError(400, "invalid-application");
  }
}

export async function POST(request: NextRequest) {
  try {
    assertSameOrigin(request);
    // Signed in before the body is read.
    const session = await requireSession();
    const body = (await readJson(request)) as Record<string, unknown> | null;
    if (!body || typeof body !== "object") throw new RequestError(400, "invalid-application");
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
