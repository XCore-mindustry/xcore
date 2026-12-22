import { Suspense } from "react";
import Form from "next/form";
import Link from "next/link";
import { notFound } from "next/navigation";
import { hasLocale, type Locale } from "@/i18n/config";
import { communityCopy } from "@/i18n/community";
import { uiCopy } from "@/i18n/ui";
import {
  CommunityWindow,
  DataUnavailable,
  Pagination,
  WindowLoading,
} from "@/components/community";
import { accent, Glyph } from "@/components/kit";
import { LinkWait, TabMark } from "@/components/marks";
import { MatchList } from "@/components/match-list";
import { glyph, type Accent } from "@/content";
import { listMatches } from "@/lib/server/stats";
import { pageNumber } from "@/lib/server/security";
import { parsePid } from "@/lib/pid";

export const metadata = { title: "XCore — Matches" };

async function Matches({
  lang,
  searchParams,
}: {
  lang: Locale;
  searchParams: Promise<Record<string, string | string[] | undefined>>;
}) {
  const t = communityCopy(lang),
    query = await searchParams;
  const pid = parsePid(query.pid) ?? undefined;
  const ladder =
    query.ladder === "pvp" || query.ladder === "minipvp" || query.ladder === "hexed"
      ? query.ladder === "pvp" ? "minipvp" : query.ladder
      : undefined;
  const result = await listMatches({
    pid,
    ladder,
    page: pageNumber(query.page),
  }).catch(() => null);
  const content = result ? (
    <>
      <MatchList
        lang={lang}
        matches={result.items}
        personal={pid !== undefined}
      />
      <Pagination
        lang={lang}
        page={result.page}
        pages={result.totalPages}
        pathname={`/${lang}/matches`}
        query={{ pid: pid !== undefined ? String(pid) : undefined, ladder }}
      />
    </>
  ) : (
    <DataUnavailable lang={lang} />
  );
  const filters: { ladder: typeof ladder; label: string; tone: Accent; glyph: string }[] = [
    { ladder: undefined, label: t.allModes, tone: "orange", glyph: glyph.list },
    { ladder: "minipvp", label: t.pvp, tone: "red", glyph: glyph.modePvp },
    { ladder: "hexed", label: t.hexed, tone: "purple", glyph: glyph.admin },
  ];
  const address = (filter: { ladder?: string; pid?: number }) => {
    const params = new URLSearchParams();
    if (filter.ladder) params.set("ladder", filter.ladder);
    if (filter.pid !== undefined) params.set("pid", String(filter.pid));
    return `/${lang}/matches${params.size ? `?${params}` : ""}`;
  };
  return (
    <CommunityWindow
      title={pid !== undefined ? `${t.playerMatches} · PID ${pid}` : t.allMatches}
      command="/matches"
      description={t.dataHint}
      tone="orange"
    >
      <div className="cx-filters">
        <nav className="cx-segments" aria-label={t.mode}>
          {filters.map((filter) => (
            <Link
              key={filter.label}
              href={address({ ladder: filter.ladder, pid })}
              scroll={false}
              aria-current={filter.ladder === ladder ? "page" : undefined}
              style={accent(filter.tone)}
            >
              <Glyph c={filter.glyph} />
              {filter.label}
              {filter.ladder === ladder ? <TabMark set="modes" /> : null}
              <LinkWait />
            </Link>
          ))}
        </nav>
        {pid !== undefined ? (
          <div className="cx-filter-on">
            <Link className="btn" href={`/${lang}/players/${pid}`}>
              <Glyph c={glyph.players} />
              {t.openPlayer}
            </Link>
            <Link className="btn" href={address({ ladder })} scroll={false}>
              <Glyph c={glyph.cancel} />
              {uiCopy(lang).allPlayers}
              <LinkWait />
            </Link>
          </div>
        ) : (
          <Form className="cx-filter-pid" action={`/${lang}/matches`} scroll={false}>
            {ladder ? <input type="hidden" name="ladder" value={ladder} /> : null}
            <label htmlFor="matches-pid">{uiCopy(lang).onePlayer}</label>
            <input
              id="matches-pid"
              type="number"
              inputMode="numeric"
              name="pid"
              min={1}
              max={2147483647}
              placeholder="PID"
              required
            />
            <button className="cx-icon-btn" type="submit" aria-label={t.filter}>
              <Glyph c={glyph.right} />
            </button>
          </Form>
        )}
      </div>
      {content}
    </CommunityWindow>
  );
}

export default async function Page({
  params,
  searchParams,
}: PageProps<"/[lang]/matches">) {
  const { lang } = await params;
  if (!hasLocale(lang)) notFound();
  return (
    <Suspense fallback={<WindowLoading
          label={communityCopy(lang).loading}
          title={communityCopy(lang).allMatches}
          description={communityCopy(lang).dataHint}
          tone="orange"
        />}>
      <Matches lang={lang} searchParams={searchParams} />
    </Suspense>
  );
}
