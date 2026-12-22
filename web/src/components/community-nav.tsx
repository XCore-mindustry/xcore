"use client";
import Link from "next/link";
import { usePathname, useSearchParams } from "next/navigation";
import { locales, type Locale } from "@/i18n/config";
import { communityCopy } from "@/i18n/community";
import { applyCopy } from "@/i18n/apply";
import { ratingCopy } from "@/i18n/rating";
import { glyph } from "@/content";
import { Glyph } from "./kit";
import { LinkWait, TabMark } from "./marks";

const items = [
  { id: "players", glyph: glyph.players },
  { id: "top", glyph: glyph.star },
  { id: "matches", glyph: glyph.modePvp },
  { id: "servers", glyph: glyph.host },
  { id: "me", glyph: glyph.link },
  { id: "apply", glyph: glyph.admin },
] as const;

/** The sections of the community pages, as the bar and the quick search list them. */
export function communitySections(lang: Locale) {
  const t = communityCopy(lang);
  const names = {
    players: t.players,
    top: t.navTop,
    matches: t.matches,
    servers: ratingCopy(lang).servers,
    me: t.navMe,
    apply: applyCopy(lang).nav,
  };
  return items.map((item) => ({ ...item, name: names[item.id], href: `/${lang}/${item.id}` }));
}

export function CommunityNav({ lang }: { lang: Locale }) {
  const path = usePathname();
  const query = useSearchParams().toString();
  return <CommunityNavLinks lang={lang} path={path} query={query} />;
}

export function CommunityNavLinks({ lang, path = "", query = "" }: { lang: Locale; path?: string; query?: string }) {
  // Keep link codes and filters when changing language.
  const here = (locale: Locale) => {
    const pathname = path ? path.replace(/^\/[a-z]{2}(?=\/|$)/, `/${locale}`) : `/${locale}/players`;
    return query ? `${pathname}?${query}` : pathname;
  };
  return (
    <>
    <nav className="cx-nav" aria-label="XCore">
      {communitySections(lang).map((item) => {
        const base = item.href;
        const on =
          path === base ||
          path.startsWith(`${base}/`) ||
          (item.id === "me" && path === `/${lang}/link`) ||
          // The season race is the top over time, so it stays under Top.
          (item.id === "top" && path === `/${lang}/season`);
        return (
          <Link key={item.id} href={base} aria-current={on ? "page" : undefined}>
            <Glyph c={item.glyph} />
            <span>{item.name}</span>
            {on ? <TabMark set="nav" /> : null}
            <LinkWait />
          </Link>
        );
      })}
    </nav>
    <nav className="lang cx-lang" aria-label="Language">
      {locales.map((locale) => (
        <Link
          key={locale}
          href={here(locale)}
          hrefLang={locale}
          lang={locale}
          aria-current={locale === lang ? "page" : undefined}
        >
          {locale.toUpperCase()}
        </Link>
      ))}
    </nav>
    </>
  );
}
