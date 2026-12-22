"use client";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useTransition } from "react";
import type { Locale } from "@/i18n/config";
import { communityCopy } from "@/i18n/community";
import { ratingCopy } from "@/i18n/rating";
import { uiCopy } from "@/i18n/ui";
import { glyph } from "@/content";
import type { SeasonRef } from "@/lib/server/ratings";
import { Glyph } from "./kit";
import { LinkWait } from "./marks";

/** Which season a page shows: one step back or forward, or any season from the list. */
export function SeasonPicker({
  lang,
  seasons,
  current,
  base,
}: {
  lang: Locale;
  /** Newest first. */
  seasons: SeasonRef[];
  current: number;
  /** The page's address with its other filters, ending where the season number goes. */
  base: string;
}) {
  const t = communityCopy(lang),
    r = ratingCopy(lang),
    u = uiCopy(lang);
  const router = useRouter();
  const [pending, start] = useTransition();
  // An address may name a season the ladder never had; it stays readable, with the real ones around it.
  const older = seasons.find((season) => season.number < current)?.number;
  const newer = seasons.findLast((season) => season.number > current)?.number;
  const known = seasons.some((season) => season.number === current);
  const step = (season: number | undefined, icon: string, label: string) =>
    season === undefined ? (
      <span className="cx-season-step" aria-hidden>
        <Glyph c={icon} />
      </span>
    ) : (
      <Link className="cx-season-step" href={`${base}${season}`} scroll={false} aria-label={`${label}: ${season}`}>
        <Glyph c={icon} />
        <LinkWait />
      </Link>
    );
  return (
    <div className="cx-season" role="group" aria-label={t.season} data-pending={pending || undefined}>
      {step(older, glyph.left, u.previousSeason)}
      <span className="cx-select">
        <select
          aria-label={t.season}
          value={current}
          disabled={seasons.length < 2 && known}
          onChange={(event) => {
            const season = event.target.value;
            start(() => router.push(`${base}${season}`, { scroll: false }));
          }}
        >
          {known ? null : (
            <option value={current}>
              {t.season} {current}
            </option>
          )}
          {seasons.map((season) => (
            <option key={season.number} value={season.number}>
              {t.season} {season.number}
              {season.status === "ACTIVE" ? ` · ${r.chartNow}` : ""}
            </option>
          ))}
        </select>
        <Glyph c={glyph.down} />
      </span>
      {step(newer, glyph.right, u.nextSeason)}
    </div>
  );
}
