import { Suspense, type ReactNode } from "react";
import { notFound } from "next/navigation";
import { hasLocale, type Locale } from "@/i18n/config";
import { communityCopy } from "@/i18n/community";
import { ratingCopy } from "@/i18n/rating";
import { CommunityWindow, DataUnavailable, Ghost, WindowLoading } from "@/components/community";
import { accent, Band, Cmd, Glyph } from "@/components/kit";
import { GameText } from "@/components/game-text";
import { LiveRefresh } from "@/components/live-refresh";
import { glyph } from "@/content";
import { serverMode } from "@/lib/server-mode";
import { getLiveServers, type LiveServer } from "@/lib/server/servers";

export const metadata = { title: "XCore — Live servers" };

function ServerCard({ server, now, lang }: { server: LiveServer; now: number; lang: Locale }) {
  const t = communityCopy(lang),
    r = ratingCopy(lang);
  const mode = serverMode(server.name, server.mode);
  // A player limit of 0 means no limit in the plugin, so there is nothing to fill.
  const limited = server.maxPlayers > 0;
  const fill = limited ? Math.min(1, server.players / server.maxPlayers) : 0;
  const full = limited && server.players >= server.maxPlayers;
  const facts: [string, ReactNode][] = [];
  if (server.map) facts.push([t.map, <GameText key="map" text={server.map} />]);
  if (server.mode) facts.push([t.mode, server.mode]);
  if (server.wave) facts.push([r.wave, server.wave.toLocaleString(lang)]);
  if (server.tps !== null) facts.push([r.tps, server.tps]);
  return (
    <section className="card cx-server" style={accent(mode?.accent ?? "gray")}>
      <Band
        as="h2"
        title={
          <>
            <Glyph c={mode?.glyph ?? glyph.players} />
            {server.name}
          </>
        }
      />
      <div className="cx-server-body">
        <p className="cx-server-players">
          <span className="cx-server-count">{server.players.toLocaleString(lang)}</span>
          <span className="cx-server-max">
            {limited ? `/ ${server.maxPlayers.toLocaleString(lang)}` : r.unlimited}
            {full ? <span className="cx-server-full"> · {r.full}</span> : null}
          </span>
        </p>
        {limited ? (
          <div
            className="cx-meter"
            role="meter"
            aria-valuemin={0}
            aria-valuemax={server.maxPlayers}
            aria-valuenow={server.players}
            aria-label={t.participants}
          >
            <span style={{ width: `${fill * 100}%` }} />
          </div>
        ) : null}
        {server.description ? (
          <p className="cx-server-about">
            <GameText text={server.description} />
          </p>
        ) : null}
        {facts.length ? (
          <dl className="cx-facts cx-facts-wide">
            {facts.map(([label, value]) => (
              <div key={label}>
                <dt>{label}</dt>
                <dd>{value}</dd>
              </div>
            ))}
          </dl>
        ) : null}
        <p className="cx-server-heard">
          <span>{r.heard(Math.max(0, Math.round((now - server.heardAt) / 1000)))}</span>
          <span>
            {r.version} {server.version}
          </span>
        </p>
      </div>
    </section>
  );
}

async function Servers({ lang }: { lang: Locale }) {
  const r = ratingCopy(lang);
  const live = await getLiveServers().catch(() => null);
  const total = live?.servers.reduce((sum, server) => sum + server.players, 0) ?? 0;
  return (
    <CommunityWindow
      title={r.serversTitle}
      tone="blue"
      description={r.serversAbout}
      aside={
        live ? (
          <div className="cx-head-aside">
            <p className="cx-loud-figure">
              <span className="cx-loud-num">{total.toLocaleString(lang)}</span>
              <span className="cx-loud-label">{r.playersNow}</span>
            </p>
            <Cmd>/servers</Cmd>
          </div>
        ) : (
          <Cmd>/servers</Cmd>
        )
      }
    >
      <LiveRefresh />
      {!live ? (
        <DataUnavailable lang={lang} />
      ) : live.servers.length ? (
        <div className="cx-servers">
          {live.servers.map((server) => (
            <ServerCard key={server.name} server={server} now={live.now} lang={lang} />
          ))}
        </div>
      ) : (
        <Ghost>{r.serversEmpty}</Ghost>
      )}
    </CommunityWindow>
  );
}

export default async function Page({ params }: PageProps<"/[lang]/servers">) {
  const { lang } = await params;
  if (!hasLocale(lang)) notFound();
  return (
    <Suspense fallback={<WindowLoading label={communityCopy(lang).loading} />}>
      <Servers lang={lang} />
    </Suspense>
  );
}
