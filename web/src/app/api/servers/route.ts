import { NextResponse } from "next/server";
import type { LiveServers } from "@/lib/live-servers";
import { getLiveServers } from "@/lib/server/servers";

/**
 * The live server list as data, for the servers page to keep itself current, or null when it cannot
 * be read. That is no 5xx: each open tab asks four times a minute, and one would set off the alert
 * about failing requests.
 */
export async function GET() {
  let body: LiveServers | null = null;
  try {
    body = await getLiveServers();
  } catch {
    /* The page tells the visitor. */
  }
  return NextResponse.json(body, { headers: { "Cache-Control": "no-store" } });
}
