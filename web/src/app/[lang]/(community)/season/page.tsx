import { Fragment, Suspense, type ReactNode } from "react";
import Link from "next/link";
import { notFound } from "next/navigation";
import { hasLocale, type Locale } from "@/i18n/config";
import { communityCopy } from "@/i18n/community";
import { ratingCopy } from "@/i18n/rating";
import {
  CommunityWindow,
  DataUnavailable,
  Ghost,
  LeagueMark,
  Notice,
  WindowLoading,
} from "@/components/community";
import { accent, Glyph } from "@/components/kit";
import { GameText } from "@/components/game-text";
import { LinkWait, TabMark } from "@/components/marks";
import { RaceBoard } from "@/components/race-board";
import { SeasonPicker } from "@/components/season-picker";
import { glyph, type Accent } from "@/content";
import { plainGameText } from "@/lib/game-text";
import { getSeasonRace, getSeasons, isRaceLadder, type RaceLadder, type SeasonRace } from "@/lib/server/ratings";

export const metadata = { title: "XCore — Season race" };

/** The two seasonal ladders, in their modes' colours, with the top board each one links back to. */
const ladders: { id: RaceLadder; tone: Accent; glyph: string; top: string }[] = [
  { id: "minipvp", tone: "red", glyph: glyph.modePvp, top: "pvp" },
  { id: "hexed", tone: "purple", glyph: glyph.admin, top: "hexed-elo" },
];

const DAY = 86_400_000;
const HOUR = 3_600_000;

/** Time left as one loud number and its unit: days, then hours, then minutes. */
function timeLeft(ms: number, lang: Locale): { value: string; unit: string } {
  const [amount, unit] =
    ms >= DAY ? [Math.floor(ms / DAY), "day"] : ms >= HOUR ? [Math.floor(ms / HOUR), "hour"] : [Math.max(1, Math.ceil(ms / 60_000)), "minute"];
  const parts = new Intl.NumberFormat(lang, { style: "unit", unit, unitDisplay: "long" }).formatToParts(amount);
  return {
    value: parts.filter((p) => p.type === "integer" || p.type === "group").map((p) => p.value).join(""),
    unit: parts.filter((p) => p.type === "unit").map((p) => p.value).join(""),
  };
}

function seasonState(race: SeasonRace, lang: Locale) {
  const r = ratingCopy(lang);
  if (race.status === "CLOSING") return <Notice>{r.closing}</Notice>;
  if (race.status === "ARCHIVED") return <Notice>{r.archived}</Notice>;
  if (race.endsAt === null) return <p className="cx-race-note">{r.noEnd}</p>;
  const left = timeLeft(Math.max(0, race.endsAt - race.asOf), lang);
  return (
    <p className="cx-race-left">
      <span className="cx-race-left-label">{r.endsIn}</span>
      <span className="cx-race-left-num">{left.value}</span>
      <span className="cx-race-left-unit">{left.unit}</span>
    </p>
  );
}

async function Race({
  lang,
  searchParams,
}: {
  lang: Locale;
  searchParams: Promise<Record<string, string | string[] | undefined>>;
}) {
  const t = communityCopy(lang),
    r = ratingCopy(lang),
    query = await searchParams;
  const ladder: RaceLadder = isRaceLadder(query.ladder) ? query.ladder : "minipvp";
  const season =
    typeof query.season === "string" && /^\d{1,6}$/.test(query.season) && Number(query.season) > 0
      ? Number(query.season)
      : undefined;
  const board = ladders.find((item) => item.id === ladder)!;
  const name = { minipvp: t.pvp, hexed: t.hexed } satisfies Record<RaceLadder, string>;
  // undefined: the database could not be read; null: the ladder has no such season.
  const [race, seasons] = await Promise.all([
    getSeasonRace(ladder, season).catch(() => undefined),
    // Without the list the race still stands; only the picker is left out.
    getSeasons(ladder).catch(() => []),
  ]);
  const picker = (current: number) =>
    seasons.length ? (
      <SeasonPicker lang={lang} seasons={seasons} current={current} base={`/${lang}/season?ladder=${ladder}&season=`} />
    ) : null;
  if (race === undefined)
    return (
      <RaceWindow lang={lang} ladder={ladder} tone={board.tone}>
        <DataUnavailable lang={lang} />
      </RaceWindow>
    );
  if (!race)
    return (
      <RaceWindow lang={lang} ladder={ladder} tone={board.tone}>
        {season ? <div className="cx-board-head">{picker(season)}</div> : null}
        <Ghost>{season ? r.raceNone : r.raceEmpty}</Ghost>
      </RaceWindow>
    );

  const days = new Intl.DateTimeFormat(lang, { day: "numeric", month: "short", year: "numeric", timeZone: "UTC" });
  const seasonName = race.name || `${t.season} ${race.season}`;
  const from = race.startsAt ?? Math.min(...race.lines.flatMap((line) => line.points.map((p) => p.at)), race.asOf);
  const to = Math.max(race.endsAt ?? race.asOf, race.asOf);
  const lines = race.lines.map((line) => ({
    id: `${line.rank}`,
    name: plainGameText(line.nickname),
    points: line.points,
  }));
  const rows = race.lines.map((line) => (
    <Fragment key={line.rank}>
      <span className="cx-race-rank">{line.rank}</span>
      <span className="cx-race-name">
        {line.pid !== null ? (
          <Link href={`/${lang}/players/${line.pid}`}>
            <GameText text={line.nickname} />
          </Link>
        ) : (
          <GameText text={line.nickname} />
        )}
      </span>
      <span className="cx-race-rating">
        <LeagueMark rating={line.rating} lang={lang} />
        {line.rating.toLocaleString(lang)}
      </span>
      <span className="cx-race-matches muted">
        {t.matches}: {line.matches}
      </span>
    </Fragment>
  ));

  return (
    <RaceWindow lang={lang} ladder={ladder} tone={board.tone}>
      <div className="cx-board-head">
        <p className="cx-board-about">
          <strong>{seasonName}</strong>
          {race.startsAt !== null && race.endsAt !== null ? ` · ${days.formatRange(race.startsAt, race.endsAt)}` : ""}
          {` · ${race.participants.toLocaleString(lang)} ${r.inSeason}`}
        </p>
        {picker(race.season)}
      </div>
      <section className="card cx-race-card">
        <div className="cx-race-top">
          {seasonState(race, lang)}
          <Link className="text-link" href={`/${lang}/top?category=${board.top}&season=${race.season}`}>
            <Glyph c={glyph.star} />
            {r.fullTable}
          </Link>
        </div>
        {lines.length ? (
          <RaceBoard
            key={`${ladder}:${race.season}`}
            lines={lines}
            rows={rows}
            lang={lang}
            from={from}
            to={to}
            now={race.status === "ACTIVE" ? race.asOf : null}
            label={r.raceChart(`${name[ladder]} · ${seasonName}`)}
            legendLabel={`${t.top} · ${seasonName}`}
          />
        ) : (
          <Ghost>{r.raceEmpty}</Ghost>
        )}
      </section>
    </RaceWindow>
  );
}

function RaceWindow({
  lang,
  ladder,
  tone,
  children,
}: {
  lang: Locale;
  ladder: RaceLadder;
  tone: Accent;
  children: ReactNode;
}) {
  const t = communityCopy(lang),
    r = ratingCopy(lang);
  const name = { minipvp: t.pvp, hexed: t.hexed } satisfies Record<RaceLadder, string>;
  return (
    <CommunityWindow title={r.race} command="/season" tone={tone} description={r.raceAbout}>
      <nav className="cx-boards cx-boards-two" aria-label={r.race}>
        {ladders.map((item) => (
          <Link
            key={item.id}
            href={`/${lang}/season?ladder=${item.id}`}
            aria-current={item.id === ladder ? "page" : undefined}
            style={accent(item.tone)}
          >
            <Glyph c={item.glyph} />
            <span className="cx-board-name">{name[item.id]}</span>
            <span className="cx-board-kind">{r.raceKind}</span>
            {item.id === ladder ? <TabMark set="boards" /> : null}
            <LinkWait />
          </Link>
        ))}
      </nav>
      {children}
    </CommunityWindow>
  );
}

export default async function Page({ params, searchParams }: PageProps<"/[lang]/season">) {
  const { lang } = await params;
  if (!hasLocale(lang)) notFound();
  return (
    <Suspense fallback={<WindowLoading
          label={communityCopy(lang).loading}
          title={ratingCopy(lang).race}
          description={ratingCopy(lang).raceAbout}
          tone="red"
        />}>
      <Race lang={lang} searchParams={searchParams} />
    </Suspense>
  );
}
