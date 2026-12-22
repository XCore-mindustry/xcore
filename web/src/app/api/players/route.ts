import { NextResponse, type NextRequest } from "next/server";
import type { PlayerHits } from "@/lib/player-hits";
import { searchPlayers } from "@/lib/server/stats";

const MAX_QUERY = 64;
const HITS = 6;

/** The first few players for the quick search: the same public fields the search page shows. */
export async function GET(request: NextRequest) {
  const query = (request.nextUrl.searchParams.get("q") ?? "").trim();
  if (!query || query.length > MAX_QUERY)
    return NextResponse.json({ error: "invalid-query" }, { status: 400, headers: { "Cache-Control": "no-store" } });
  try {
    const { items, total } = await searchPlayers(query, 1, HITS);
    const body: PlayerHits = {
      items: items.map(({ pid, nickname, username, online }) => ({ pid, nickname, username, online: Boolean(online) })),
      total,
    };
    return NextResponse.json(body, { headers: { "Cache-Control": "public, max-age=30" } });
  } catch {
    return NextResponse.json({ error: "unavailable" }, { status: 503, headers: { "Cache-Control": "no-store" } });
  }
}
