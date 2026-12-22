"use client";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useId, useRef, useState, type KeyboardEvent, type ReactNode } from "react";
import type { Locale } from "@/i18n/config";
import { communityCopy } from "@/i18n/community";
import { ratingCopy } from "@/i18n/rating";
import { uiCopy } from "@/i18n/ui";
import { glyph } from "@/content";
import { worthSearching } from "@/lib/player-hits";
import { communitySections } from "./community-nav";
import { GameText } from "./game-text";
import { Glyph } from "./kit";
import { clearRecentPlayers, useRecentPlayers } from "./recent-players";
import { usePlayerHits } from "./use-player-hits";

type Entry = { key: string; href: string; icon: string; title: ReactNode; note?: string; online?: boolean };
type Group = { id: string; title: string; entries: Entry[] };

const typing = (target: EventTarget | null) =>
  target instanceof HTMLElement && (target.isContentEditable || /^(INPUT|TEXTAREA|SELECT)$/.test(target.tagName));

/**
 * The search in the bar: players as you type, the pages of the site, and the profiles opened lately.
 * "/" or Ctrl+K opens it from anywhere. A combobox: focus stays in the field, arrows move the option.
 */
export function QuickSearch({ lang }: { lang: Locale }) {
  const t = communityCopy(lang),
    u = uiCopy(lang);
  const router = useRouter();
  const dialog = useRef<HTMLDialogElement>(null);
  const id = useId();
  const [text, setText] = useState("");
  const [index, setIndex] = useState(0);
  const recent = useRecentPlayers();
  const query = text.trim();
  const { answer, pending } = usePlayerHits(text);

  useEffect(() => {
    const open = (event: globalThis.KeyboardEvent) => {
      const slash = event.key === "/" && !event.ctrlKey && !event.metaKey && !event.altKey && !typing(event.target);
      const chord = (event.ctrlKey || event.metaKey) && !event.shiftKey && !event.altKey && event.code === "KeyK";
      // Another dialog owns the keyboard while it is open.
      if ((!slash && !chord) || document.querySelector("dialog[open]")) return;
      event.preventDefault();
      dialog.current?.showModal();
    };
    window.addEventListener("keydown", open);
    return () => window.removeEventListener("keydown", open);
  }, []);

  const pages: Entry[] = [
    ...communitySections(lang).map((page) => ({ key: page.id, href: page.href, icon: page.glyph, title: page.name })),
    { key: "season", href: `/${lang}/season`, icon: glyph.star, title: ratingCopy(lang).race },
  ];
  const groups: Group[] = [];
  if (query) {
    const items: Entry[] = (answer?.items ?? []).map((player) => ({
      key: `player-${player.pid}`,
      href: `/${lang}/players/${player.pid}`,
      icon: glyph.players,
      title: <GameText text={player.nickname} />,
      note: `PID ${player.pid}${player.username ? ` · @${player.username}` : ""}`,
      online: player.online,
    }));
    if (answer && answer.total > answer.items.length)
      items.push({
        key: "all",
        href: `/${lang}/players?q=${encodeURIComponent(answer.query)}`,
        icon: glyph.list,
        title: u.quickAll(answer.total.toLocaleString(lang)),
      });
    if (items.length) groups.push({ id: "players", title: t.players, entries: items });
    const wanted = query.toLocaleLowerCase(lang);
    const found = pages.filter((page) => String(page.title).toLocaleLowerCase(lang).includes(wanted));
    if (found.length) groups.push({ id: "pages", title: u.quickPages, entries: found });
  } else {
    if (recent.length)
      groups.push({
        id: "recent",
        title: u.quickRecent,
        entries: recent.map((player) => ({
          key: `recent-${player.pid}`,
          href: `/${lang}/players/${player.pid}`,
          icon: glyph.players,
          title: <GameText text={player.nickname} />,
          note: `PID ${player.pid}`,
        })),
      });
    groups.push({ id: "pages", title: u.quickPages, entries: pages });
  }
  const entries = groups.flatMap((group) => group.entries);
  const current = entries[Math.min(index, entries.length - 1)];
  const optionId = (entry: Entry) => `${id}-${entry.key}`;
  const nothing = worthSearching(query) && !pending && answer !== null && !answer.items.length;

  function close() {
    dialog.current?.close();
  }

  function key(event: KeyboardEvent<HTMLInputElement>) {
    // An input method is still composing the word.
    if (event.nativeEvent.isComposing) return;
    const step = event.key === "ArrowDown" ? 1 : event.key === "ArrowUp" ? -1 : 0;
    if (step && entries.length) {
      event.preventDefault();
      const next = (Math.min(index, entries.length - 1) + step + entries.length) % entries.length;
      setIndex(next);
      document.getElementById(optionId(entries[next]!))?.scrollIntoView({ block: "nearest" });
    } else if (event.key === "Enter") {
      event.preventDefault();
      // The list still answers an older query, so it must not decide where Enter goes.
      const href = pending ? `/${lang}/players?q=${encodeURIComponent(query)}` : current?.href;
      if (!href) return;
      close();
      router.push(href);
    }
  }

  return (
    <>
      <button type="button" className="cx-find" aria-label={u.quickOpen} aria-haspopup="dialog" onClick={() => dialog.current?.showModal()}>
        <Glyph c={glyph.zoom} />
        <span className="cx-find-label">{u.quickOpen}</span>
        <kbd aria-hidden>/</kbd>
      </button>
      <dialog
        ref={dialog}
        className="cx-quick window"
        aria-label={u.quickOpen}
        onClick={(event) => event.target === event.currentTarget && close()}
        onClose={() => {
          setText("");
          setIndex(0);
        }}
      >
        <div className="cx-quick-box">
          <div className="cx-quick-field" data-pending={pending || undefined}>
            <Glyph c={glyph.zoom} />
            <input
              autoFocus
              type="text"
              role="combobox"
              aria-expanded={entries.length > 0}
              aria-controls={`${id}-list`}
              aria-activedescendant={current ? optionId(current) : undefined}
              aria-autocomplete="list"
              aria-label={u.quickHint}
              placeholder={u.quickHint}
              value={text}
              maxLength={64}
              autoComplete="off"
              autoCapitalize="off"
              spellCheck={false}
              enterKeyHint="go"
              onChange={(event) => {
                setText(event.target.value);
                setIndex(0);
              }}
              onKeyDown={key}
            />
            <button type="button" className="cx-icon-btn" aria-label={u.close} onClick={close}>
              <Glyph c={glyph.cancel} />
            </button>
          </div>
          <p className="sr-only" role="status">
            {query ? (pending ? u.searching : answer ? (answer.failed ? u.quickFailed : u.found(String(answer.total))) : "") : ""}
          </p>
          {nothing ? <p className="cx-quick-none">{answer.failed ? u.quickFailed : u.quickNone}</p> : null}
          <div id={`${id}-list`} role="listbox" aria-label={u.quickOpen} className="cx-quick-list">
            {groups.map((group) => (
              <div key={group.id} role="group" aria-labelledby={`${id}-${group.id}-title`}>
                <p className="cx-quick-title" id={`${id}-${group.id}-title`}>
                  {group.title}
                </p>
                {group.entries.map((entry) => (
                  <Link
                    key={entry.key}
                    id={optionId(entry)}
                    role="option"
                    tabIndex={-1}
                    aria-selected={entry === current}
                    className="cx-quick-item"
                    href={entry.href}
                    prefetch={false}
                    onPointerMove={() => entry !== current && setIndex(entries.indexOf(entry))}
                    onClick={close}
                  >
                    <Glyph c={entry.icon} />
                    <span className="cx-quick-name">{entry.title}</span>
                    {entry.online ? <span className="cx-online"><span className="cx-dot" aria-hidden />{t.online}</span> : null}
                    {entry.note ? <span className="cx-code">{entry.note}</span> : null}
                    <Glyph c={glyph.right} className="cx-quick-go" />
                  </Link>
                ))}
              </div>
            ))}
          </div>
          <div className="cx-quick-foot">
            {entries.length ? (
              <span className="cx-quick-keys" aria-hidden>
                <kbd>↑</kbd>
                <kbd>↓</kbd> {u.quickMove} <kbd>Enter</kbd> {u.quickGo}
              </span>
            ) : null}
            {!query && recent.length ? (
              <button type="button" className="cx-quick-clear" onClick={clearRecentPlayers}>
                {u.quickRecent}: {u.quickClear.toLocaleLowerCase(lang)}
              </button>
            ) : null}
          </div>
        </div>
      </dialog>
    </>
  );
}
