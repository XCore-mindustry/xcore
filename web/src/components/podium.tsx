import Link from "next/link";
import type { ReactNode } from "react";
import type { Locale } from "@/i18n/config";
import type { LeaderboardEntry } from "@/lib/server/stats-types";
import { LeagueMark } from "./community";
import { GameText } from "./game-text";

/** The first three of a board, the leader widest: the rest of the page is a table, this is the prize. */
export function Podium({
  entries,
  lang,
  label,
  seasonal,
  value,
  note,
}: {
  entries: LeaderboardEntry[];
  lang: Locale;
  label: string;
  /** Seasonal boards rank by rating, which has a league; hours and points do not. */
  seasonal: boolean;
  value: (entry: LeaderboardEntry) => ReactNode;
  note: (entry: LeaderboardEntry) => ReactNode;
}) {
  return (
    <ol className="cx-podium" aria-label={label}>
      {entries.map((entry) => {
        const place = (
          <>
            <span className="cx-podium-rank">{entry.rank}</span>
            <span className="cx-podium-who">
              <span className="cx-podium-name">
                <GameText text={entry.nickname} />
              </span>
              <span className="cx-podium-note">{note(entry)}</span>
            </span>
            <span className="cx-podium-value">
              {seasonal ? <LeagueMark rating={entry.value} lang={lang} /> : null}
              {value(entry)}
            </span>
          </>
        );
        return (
          <li key={entry.rank}>
            {entry.pid !== null ? <Link href={`/${lang}/players/${entry.pid}`}>{place}</Link> : <div>{place}</div>}
          </li>
        );
      })}
    </ol>
  );
}
