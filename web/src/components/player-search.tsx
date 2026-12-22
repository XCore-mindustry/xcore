"use client";
import Form from "next/form";
import { useRouter } from "next/navigation";
import { useEffect, useRef, useState, useTransition } from "react";
import type { Locale } from "@/i18n/config";
import { communityCopy } from "@/i18n/community";
import { uiCopy } from "@/i18n/ui";
import { glyph } from "@/content";
import { worthSearching } from "@/lib/player-hits";
import { Glyph } from "./kit";

const DEBOUNCE_MS = 260;

/**
 * The players page's search field: results follow the typing, and the address always names the
 * search so it can be shared. Without JavaScript, and on Enter, it is a plain GET form.
 */
export function PlayerSearch({ lang, q }: { lang: Locale; q: string }) {
  const t = communityCopy(lang),
    u = uiCopy(lang);
  const router = useRouter();
  const input = useRef<HTMLInputElement>(null);
  const [pending, start] = useTransition();
  const [value, setValue] = useState(q);
  const [sent, setSent] = useState(q);
  const [seen, setSeen] = useState(q);
  // The address changed by itself (Back, a link to a clean search): the field follows it.
  if (q !== seen && !pending) {
    setSeen(q);
    if (q !== sent) {
      setSent(q);
      setValue(q);
    }
  }

  useEffect(() => {
    const next = value.trim();
    if (next === sent || (next && !worthSearching(next))) return;
    const timer = window.setTimeout(() => {
      setSent(next);
      start(() =>
        router.replace(next ? `/${lang}/players?q=${encodeURIComponent(next)}` : `/${lang}/players`, { scroll: false }),
      );
    }, DEBOUNCE_MS);
    return () => window.clearTimeout(timer);
  }, [value, sent, lang, router]);

  return (
    <Form
      action={`/${lang}/players`}
      className="cx-search"
      role="search"
      replace
      scroll={false}
      data-pending={pending || undefined}
      onSubmit={() => setSent(value.trim())}
    >
      <label htmlFor="player-search" className="sr-only">
        {t.search}
      </label>
      <Glyph c={glyph.zoom} />
      <input
        ref={input}
        id="player-search"
        name="q"
        type="search"
        placeholder={t.searchHint}
        value={value}
        onChange={(event) => setValue(event.target.value)}
        maxLength={64}
        required
        autoComplete="off"
        autoCapitalize="off"
        spellCheck={false}
        enterKeyHint="search"
      />
      {value ? (
        <button
          type="button"
          className="cx-icon-btn"
          aria-label={u.clear}
          onClick={() => {
            setValue("");
            input.current?.focus();
          }}
        >
          <Glyph c={glyph.cancel} />
        </button>
      ) : null}
      <button className="btn-primary" type="submit">
        {t.find}
      </button>
    </Form>
  );
}
