import { Suspense } from "react";
import Link from "next/link";
import { notFound } from "next/navigation";
import { hasLocale, type Locale } from "@/i18n/config";
import { communityCopy } from "@/i18n/community";
import { ratingCopy } from "@/i18n/rating";
import { uiCopy } from "@/i18n/ui";
import {
  CommunityWindow,
  DataUnavailable,
  Ghost,
  hours,
  LeagueMark,
  Pagination,
  WindowLoading,
} from "@/components/community";
import { accent, Glyph } from "@/components/kit";
import { LinkWait, TabMark } from "@/components/marks";
import { Podium } from "@/components/podium";
import { SeasonPicker } from "@/components/season-picker";
import { glyph, type Accent } from "@/content";
import { getSeasons } from "@/lib/server/ratings";
import { getLeaderboard } from "@/lib/server/stats";
import { pageNumber } from "@/lib/server/security";
import type { LeaderboardCategory, LeaderboardEntry } from "@/lib/server/stats-types";
import { GameText } from "@/components/game-text";

export const metadata = { title: "XCore — Top players" };

/** Each board in the colour of its mode; legacy Hexed points stay gray so they never pass for HexedCore Elo. */
const boards: { id: LeaderboardCategory; tone: Accent; glyph: string }[] = [
  { id: "pvp", tone: "red", glyph: glyph.modePvp },
  { id: "hexed-elo", tone: "purple", glyph: glyph.admin },
  { id: "hexed", tone: "gray", glyph: glyph.map },
  { id: "playtime", tone: "gold", glyph: glyph.play },
];

async function Top({
  lang,
  searchParams,
}: {
  lang: Locale;
  searchParams: Promise<Record<string, string | string[] | undefined>>;
}) {
  const t = communityCopy(lang),
    query = await searchParams;
  const category: LeaderboardCategory =
    query.category === "hexed" || query.category === "hexed-elo"
      ? query.category
      : query.category === "playtime"
        ? "playtime"
        : "pvp";
  const seasonal = category === "pvp" || category === "hexed-elo";
  const season =
    typeof query.season === "string" &&
    /^\d{1,6}$/.test(query.season) &&
    Number(query.season) > 0
      ? Number(query.season)
      : undefined;
  const ladder = category === "pvp" ? "minipvp" : "hexed";
  const [result, seasons] = await Promise.all([
    getLeaderboard(category, pageNumber(query.page), season).catch(() => null),
    // Without the list the board still stands; only the picker is left out.
    seasonal ? getSeasons(ladder).catch(() => []) : [],
  ]);
  const board = boards.find((b) => b.id === category)!;
  const label = {
    pvp: [t.pvp, t.catPvp, t.aboutPvp],
    "hexed-elo": [t.hexed, t.catHexedElo, t.aboutHexedElo],
    hexed: [t.hexedPoints, t.catHexedPoints, t.aboutHexedPoints],
    playtime: [t.playtime, t.catPlaytime, t.aboutPlaytime],
  } satisfies Record<LeaderboardCategory, string[]>;
  const valueName =
    category === "playtime" ? t.playtime : category === "hexed" ? t.points : t.rating;
  const show = (value: number) => (category === "playtime" ? hours(value, lang, t) : value.toLocaleString(lang));
  const rate = (entry: LeaderboardEntry) =>
    entry.matches ? `${Math.round(((entry.wins ?? 0) * 100) / entry.matches)}%` : "—";
  // A page of one or two players is a short table, not a podium with an empty step.
  const podium = result?.page === 1 && result.items.length >= 3 ? result.items.slice(0, 3) : [];
  const rows = result?.items.slice(podium.length) ?? [];
  const content = result ? (
    <>
      {podium.length ? (
        <Podium
          entries={podium}
          lang={lang}
          label={uiCopy(lang).podium}
          seasonal={seasonal}
          value={(entry) => show(entry.value)}
          note={(entry) =>
            seasonal ? (
              <>
                <span>{`${t.matches}: ${entry.matches ?? 0}`}</span>
                <span>{`${t.winRate}: ${rate(entry)}`}</span>
              </>
            ) : (
              `PID ${entry.pid}`
            )
          }
        />
      ) : null}
      {!rows.length && podium.length ? null : rows.length ? (
        <div className="cx-table-wrap">
          <table className="cx-table cx-top">
            <caption className="sr-only">
              {label[category][0]}
              {result.season ? ` · ${t.season} ${result.season}` : ""}
            </caption>
            <thead>
              <tr>
                <th scope="col" className="cx-rank-col">
                  {t.rank}
                </th>
                <th scope="col">{t.nickname}</th>
                <th scope="col" className="number">
                  {valueName}
                </th>
                {seasonal ? (
                  <>
                    <th scope="col" className="number cx-hide-sm">
                      {t.matches}
                    </th>
                    <th scope="col" className="number cx-hide-sm">
                      {t.winRate}
                    </th>
                  </>
                ) : null}
              </tr>
            </thead>
            <tbody>
              {rows.map((entry) => (
                <tr key={entry.rank} className={entry.pid !== null ? "cx-row-link" : undefined}>
                  <td className="cx-rank">{entry.rank}</td>
                  <td className="cx-top-name">
                    {entry.pid !== null ? (
                      <Link href={`/${lang}/players/${entry.pid}`}><GameText text={entry.nickname} /></Link>
                    ) : (
                      <GameText text={entry.nickname} />
                    )}
                    {seasonal ? (
                      <span className="cx-show-sm muted">
                        {t.matches}: {entry.matches ?? 0}
                      </span>
                    ) : null}
                  </td>
                  <td className="number cx-value">
                    {seasonal ? <LeagueMark rating={entry.value} lang={lang} /> : null}
                    {show(entry.value)}
                  </td>
                  {seasonal ? (
                    <>
                      <td className="number cx-hide-sm">{entry.matches ?? 0}</td>
                      <td className="number cx-hide-sm">{rate(entry)}</td>
                    </>
                  ) : null}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : (
        <Ghost>{t.emptyTop}</Ghost>
      )}
      <Pagination
        lang={lang}
        page={result.page}
        pages={result.totalPages}
        pathname={`/${lang}/top`}
        query={{ category, season: season ? String(season) : undefined }}
      />
    </>
  ) : (
    <DataUnavailable lang={lang} />
  );
  return (
    <CommunityWindow title={t.top} command="/top" tone={board.tone}>
      <nav className="cx-boards" aria-label={t.top}>
        {boards.map((item) => (
          <Link
            key={item.id}
            href={`/${lang}/top?category=${item.id}`}
            aria-current={item.id === category ? "page" : undefined}
            style={accent(item.tone)}
          >
            <Glyph c={item.glyph} />
            <span className="cx-board-name">{label[item.id][0]}</span>
            <span className="cx-board-kind">{label[item.id][1]}</span>
            {item.id === category ? <TabMark set="boards" /> : null}
            <LinkWait />
          </Link>
        ))}
      </nav>
      <div className="cx-board-head">
        <p className="cx-board-about">
          {result?.season ? (
            <strong>
              {t.season} {result.season}.{" "}
            </strong>
          ) : null}
          {label[category][2]}
        </p>
        {result?.season && seasons.length ? (
          <SeasonPicker
            lang={lang}
            seasons={seasons}
            current={result.season}
            base={`/${lang}/top?category=${category}&season=`}
          />
        ) : null}
        {seasonal ? (
          <Link
            className="text-link"
            href={`/${lang}/season?ladder=${category === "pvp" ? "minipvp" : "hexed"}${(result?.season ?? season) ? `&season=${result?.season ?? season}` : ""}`}
          >
            <Glyph c={glyph.star} />
            {ratingCopy(lang).race}
          </Link>
        ) : null}
      </div>
      {content}
    </CommunityWindow>
  );
}

export default async function Page({
  params,
  searchParams,
}: PageProps<"/[lang]/top">) {
  const { lang } = await params;
  if (!hasLocale(lang)) notFound();
  return (
    <Suspense fallback={<WindowLoading label={communityCopy(lang).loading} title={communityCopy(lang).top} tone="red" shape="table" />}>
      <Top lang={lang} searchParams={searchParams} />
    </Suspense>
  );
}
