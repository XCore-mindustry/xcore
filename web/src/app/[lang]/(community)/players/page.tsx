import { Suspense } from "react";
import Link from "next/link";
import { notFound } from "next/navigation";
import { hasLocale, type Locale } from "@/i18n/config";
import { communityCopy } from "@/i18n/community";
import { uiCopy } from "@/i18n/ui";
import {
  Avatar,
  CommunityWindow,
  DataUnavailable,
  Ghost,
  hours,
  OnlineMark,
  Pagination,
  WindowLoading,
} from "@/components/community";
import { Band, Glyph } from "@/components/kit";
import { PlayerSearch } from "@/components/player-search";
import { glyph } from "@/content";
import { getLeaderboard, searchPlayers } from "@/lib/server/stats";
import { pageNumber } from "@/lib/server/security";
import { GameText } from "@/components/game-text";

export const metadata = { title: "XCore — Players" };

/** Before a search there is still somebody to look at: the players who spent the most time here. */
async function Regulars({ lang }: { lang: Locale }) {
  const t = communityCopy(lang);
  const regulars = await getLeaderboard("playtime", 1, undefined, 8).catch(() => null);
  if (!regulars) return <DataUnavailable lang={lang} />;
  if (!regulars.items.length) return <Ghost>{t.emptyTop}</Ghost>;
  return (
    <section className="card">
      <Band as="h2" title={uiCopy(lang).mostTime} cmds={["/top"]} />
      <ol className="cx-regulars">
        {regulars.items.map((player) => (
          <li key={player.rank}>
            <Link href={`/${lang}/players/${player.pid}`}>
              <Avatar />
              <span className="cx-regular-name">
                <GameText text={player.nickname} />
              </span>
              <span className="cx-num">{hours(player.value, lang, t)}</span>
            </Link>
          </li>
        ))}
      </ol>
      <div className="cx-card-body">
        <Link className="text-link" href={`/${lang}/top?category=playtime`}>
          {t.top}
          <Glyph c={glyph.right} />
        </Link>
      </div>
    </section>
  );
}

async function Players({
  lang,
  searchParams,
}: {
  lang: Locale;
  searchParams: Promise<Record<string, string | string[] | undefined>>;
}) {
  const t = communityCopy(lang),
    query = await searchParams,
    q = typeof query.q === "string" ? query.q.slice(0, 64).trim() : "";
  const result = q
    ? await searchPlayers(q, pageNumber(query.page)).catch(() => undefined)
    : null;
  const content =
    result === undefined ? (
      <DataUnavailable lang={lang} />
    ) : result ? (
      result.items.length ? (
        <>
          <p className="cx-found" role="status">
            {uiCopy(lang).found(result.total.toLocaleString(lang))}
          </p>
          <ol className="cx-rows">
            {result.items.map((player) => (
              <li key={player.pid}>
                <Link className="cx-row cx-player" href={`/${lang}/players/${player.pid}`}>
                  <Avatar />
                  <span className="cx-row-main">
                    <span className="cx-row-title"><GameText text={player.nickname} /></span>
                    <span className="cx-row-meta">
                      <span className="cx-code">PID {player.pid}</span>
                      {player.online ? (
                        <>
                          {" · "}
                          <OnlineMark label={t.online} />
                        </>
                      ) : null}
                      {player.username ? <span className="cx-username"> · @{player.username}</span> : null}
                    </span>
                  </span>
                  <span className="cx-row-stat">
                    <span className="cx-row-label">{t.playtime}</span>
                    <span className="cx-num">{hours(player.totalPlayTime, lang, t)}</span>
                  </span>
                  <Glyph c={glyph.right} className="cx-row-go" />
                </Link>
              </li>
            ))}
          </ol>
          <Pagination
            lang={lang}
            page={result.page}
            pages={result.totalPages}
            pathname={`/${lang}/players`}
            query={{ q }}
          />
        </>
      ) : (
        <Ghost>{t.emptyPlayers}</Ghost>
      )
    ) : (
      <Regulars lang={lang} />
    );
  return (
    <CommunityWindow title={t.players} description={t.searchIntro} tone="blue" command="/stats">
      <PlayerSearch lang={lang} q={q} />
      <div className="cx-results">{content}</div>
    </CommunityWindow>
  );
}

export default async function Page({
  params,
  searchParams,
}: PageProps<"/[lang]/players">) {
  const { lang } = await params;
  if (!hasLocale(lang)) notFound();
  return (
    <Suspense fallback={<WindowLoading
          label={communityCopy(lang).loading}
          title={communityCopy(lang).players}
          description={communityCopy(lang).searchIntro}
          tone="blue"
        />}>
      <Players lang={lang} searchParams={searchParams} />
    </Suspense>
  );
}
