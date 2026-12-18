import Link from "next/link";
import type { Locale } from "@/i18n/config";
import { communityCopy } from "@/i18n/community";
import { ratingCopy } from "@/i18n/rating";
import { formatDate } from "@/lib/format";
import { plainGameText } from "@/lib/game-text";
import type { RatingPoint } from "@/lib/rating-series";
import { getRatingHistory, isRaceLadder } from "@/lib/server/ratings";
import { glyph } from "@/content";
import { Ghost } from "./community";
import { Glyph } from "./kit";
import { RatingChart } from "./rating-chart";

/** The table twin of a rating chart: every plotted point, newest first, behind a disclosure. */
export function RatingTable({ points, lang }: { points: RatingPoint[]; lang: Locale }) {
  const t = communityCopy(lang),
    r = ratingCopy(lang);
  return (
    <details className="cx-chart-table">
      <summary>{r.tableView}</summary>
      <div className="cx-table-wrap">
        <table className="cx-table">
          <thead>
            <tr>
              <th scope="col">{r.when}</th>
              <th scope="col" className="number">
                {t.rating}
              </th>
            </tr>
          </thead>
          <tbody>
            {points.toReversed().map((point) => (
              <tr key={point.at}>
                <td>{formatDate(new Date(point.at).toISOString(), lang)}</td>
                <td className="number">{point.rating.toLocaleString(lang)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </details>
  );
}

/** A standing card's rating line for its season, streamed in after the card itself. */
export async function RatingHistory({
  lang,
  pid,
  nickname,
  ladder,
  season,
}: {
  lang: Locale;
  pid: number;
  nickname: string;
  ladder: string;
  season: number;
}) {
  const r = ratingCopy(lang);
  // The chart is an extra on a profile: if it cannot load, the card above still tells the story.
  const points = await getRatingHistory(pid, ladder, season).catch(() => null);
  if (!points) return null;
  const race = isRaceLadder(ladder) ? (
    <Link className="text-link cx-race-link" href={`/${lang}/season?ladder=${ladder}&season=${season}`}>
      <Glyph c={glyph.star} />
      {r.race}
    </Link>
  ) : null;
  const first = points[0];
  const last = points.at(-1);
  if (points.length < 2 || !first || !last)
    return (
      <div className="cx-history">
        <Ghost>{r.historyEmpty}</Ghost>
        {race}
      </div>
    );
  return (
    <div className="cx-history">
      <h3 className="cx-history-title">{r.history}</h3>
      <RatingChart
        lines={[{ id: String(pid), name: plainGameText(nickname), points }]}
        lang={lang}
        from={first.at}
        to={last.at}
        label={r.historyChart(plainGameText(nickname))}
      />
      <div className="cx-history-foot">
        <RatingTable points={points} lang={lang} />
        {race}
      </div>
    </div>
  );
}
