import { NextResponse } from "next/server";
import type { LiveServers } from "@/lib/live-servers";
import { getLiveServers } from "@/lib/server/servers";

/** The live server list as data, for the servers page to keep itself current. */
export async function GET() {
  const headers = { "Cache-Control": "no-store" };
  try {
    const body: LiveServers = await getLiveServers();
    return NextResponse.json(body, { headers });
  } catch {
    return NextResponse.json({ error: "unavailable" }, { status: 503, headers });
  }
}
