import Link from "next/link";
import type { Locale } from "@/i18n/config";
import { communityCopy } from "@/i18n/community";
import { formatDay, formatDuration, formatTime, groupByDay } from "@/lib/format";
import { plainGameText } from "@/lib/game-text";
import type { PublicMatchSummary } from "@/lib/server/stats-types";
import { accent, Glyph } from "./kit";
import { glyph } from "@/content";
import { Ghost, ladderOf } from "./community";
import { GameText } from "./game-text";

const matchHref = (match: PublicMatchSummary, lang: Locale) =>
  `/${lang}/matches/${encodeURIComponent(match.matchId)}${match.ladder ? `?ladder=${encodeURIComponent(match.ladder)}` : ""}`;

const when = (match: PublicMatchSummary) => match.endedAt ?? match.startedAt;

/** Matches as log rows under their day: the whole row opens the match, its cell carries the mode. */
export function MatchList({
  lang,
  matches,
  personal = false,
  as: Tag = "h2",
}: {
  lang: Locale;
  matches: PublicMatchSummary[];
  personal?: boolean;
  /** The day headings' level: one below the heading above the list. */
  as?: "h2" | "h3";
}) {
  const t = communityCopy(lang);
  if (!matches.length) return <Ghost>{t.emptyMatches}</Ghost>;
  return groupByDay(matches, when).map(({ day, items }) => {
    const heading = day ? formatDay(day, lang) : null;
    return (
      <section key={day ?? "undated"} className="cx-day">
        <div className="cx-day-head">
          <Tag>
            {heading?.near ? <strong>{heading.near}</strong> : null} {heading?.date ?? t.unknown}
          </Tag>
          {heading ? <span>UTC</span> : null}
        </div>
        <ol className="cx-rows">
          {items.map((match) => (
            <MatchRow key={`${match.ladder ?? "game"}:${match.matchId}`} lang={lang} match={match} personal={personal} />
          ))}
        </ol>
      </section>
    );
  });
}

function MatchRow({ lang, match, personal }: { lang: Locale; match: PublicMatchSummary; personal: boolean }) {
  const t = communityCopy(lang);
  const mode = ladderOf(match.ladder, match.gameMode, t);
  const outcome = match.playerOutcome;
  return (
    <li style={accent(mode.tone)}>
      <Link className="cx-row cx-match" href={matchHref(match, lang)}>
        <span className="cx-match-mode">
          <Glyph c={mode.glyph} />
        </span>
        <span className="cx-row-main">
          <span className="cx-row-title">
            {match.map ? <GameText text={match.map} /> : `${t.match} ${match.matchId.slice(0, 8)}`}
          </span>
          <span className="cx-row-meta">
            <span className="cx-mode">{mode.label}</span>
            {match.season ? ` · ${t.season}\u00a0${match.season}` : ""}
            {` ·\u00a0${formatTime(when(match), lang)}`}
          </span>
        </span>
        <span className="cx-match-stats">
          <span className="cx-row-stat">
            <span className="cx-row-label">{t.duration}</span>
            <span className="cx-num">{formatDuration(match.durationSeconds)}</span>
          </span>
          {personal ? (
            <span className="cx-row-stat">
              <span className="cx-row-label cx-result-label">{t.result}</span>
              {outcome ? (
                <span className="cx-num" data-result={outcome.win ? "win" : "loss"}>
                  {resultOf(outcome, lang)}
                  {outcome.ratingDelta !== null ? (
                    <span className="cx-delta" data-sign={Math.sign(outcome.ratingDelta)}>
                      {` ${signed(outcome.ratingDelta)}`}
                    </span>
                  ) : null}
                </span>
              ) : (
                <span className="cx-num">—</span>
              )}
            </span>
          ) : (
            <span className="cx-row-stat">
              <span className="cx-row-label">{t.participants}</span>
              <span className="cx-num">{match.playerCount}</span>
            </span>
          )}
        </span>
        <Glyph c={glyph.right} className="cx-row-go" />
      </Link>
    </li>
  );
}

const signed = (delta: number) => `${delta > 0 ? "+" : ""}${delta}`;

function resultOf(outcome: NonNullable<PublicMatchSummary["playerOutcome"]>, lang: Locale): string {
  const t = communityCopy(lang);
  return outcome.win ? t.winner : outcome.placement ? `#${outcome.placement}` : t.loss;
}

/** A player's last matches as one strip, oldest first: a lit cell for a win, a ghost for the rest. */
export function FormStrip({ lang, matches, label }: { lang: Locale; matches: PublicMatchSummary[]; label: string }) {
  const t = communityCopy(lang);
  const played = matches.filter((match) => match.playerOutcome).toReversed();
  if (played.length < 2) return null;
  return (
    <div className="cx-form-strip">
      <p>{label}</p>
      <ol>
        {played.map((match) => {
          const outcome = match.playerOutcome!;
          const mode = ladderOf(match.ladder, match.gameMode, t);
          const map = match.map ? plainGameText(match.map) : t.match;
          const said = `${mode.label}, ${map}: ${resultOf(outcome, lang)}${outcome.ratingDelta !== null ? ` ${signed(outcome.ratingDelta)}` : ""}`;
          return (
            <li key={`${match.ladder ?? "game"}:${match.matchId}`} style={accent(mode.tone)}>
              <Link href={matchHref(match, lang)} prefetch={false} data-win={outcome.win || undefined} aria-label={said} title={said}>
                <Glyph c={mode.glyph} />
              </Link>
            </li>
          );
        })}
      </ol>
    </div>
  );
}
