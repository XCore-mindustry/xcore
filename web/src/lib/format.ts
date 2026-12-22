import type { Locale } from "@/i18n/config";

export function formatDate(value: string | null, lang: Locale): string {
  if (!value || Number.isNaN(Date.parse(value))) return "—";
  return `${new Intl.DateTimeFormat(lang, { dateStyle: "medium", timeStyle: "short", timeZone: "UTC" }).format(new Date(value))} UTC`;
}

export function formatDuration(seconds: number | null): string {
  if (seconds === null || !Number.isFinite(seconds) || seconds < 0) return "—";
  const value = Math.floor(seconds);
  return `${Math.floor(value / 60)}:${String(value % 60).padStart(2, "0")}`;
}

/** The time of day in UTC, without the zone: a day heading above it already names it. */
export function formatTime(value: string | null, lang: Locale): string {
  if (!value || Number.isNaN(Date.parse(value))) return "—";
  const time = new Intl.DateTimeFormat(lang, { timeStyle: "short", timeZone: "UTC" }).format(new Date(value));
  return time.replace(/\s/g, "\u00a0"); // "12:01 PM" never breaks in two
}

const DAY = 86_400_000;

/** A UTC day as a heading: "Today" or "Yesterday" in the page's language, otherwise null, and its date. */
export function formatDay(day: string, lang: Locale, now = Date.now()): { near: string | null; date: string } {
  const at = Date.parse(`${day}T00:00:00Z`);
  const ago = Math.round((Math.floor(now / DAY) * DAY - at) / DAY);
  const thisYear = new Date(now).getUTCFullYear() === new Date(at).getUTCFullYear();
  const date = new Intl.DateTimeFormat(lang, {
    day: "numeric",
    month: "long",
    ...(thisYear ? {} : { year: "numeric" }),
    timeZone: "UTC",
  }).format(at);
  if (ago !== 0 && ago !== 1) return { near: null, date };
  const near = new Intl.RelativeTimeFormat(lang, { numeric: "auto" }).format(-ago, "day");
  return { near: near.charAt(0).toLocaleUpperCase(lang) + near.slice(1), date };
}

/** Consecutive items that fall on the same UTC day, in the order given. Items without a date form their own group. */
export function groupByDay<T>(items: readonly T[], when: (item: T) => string | null): { day: string | null; items: T[] }[] {
  const groups: { day: string | null; items: T[] }[] = [];
  for (const item of items) {
    const value = when(item);
    const day = value && !Number.isNaN(Date.parse(value)) ? new Date(value).toISOString().slice(0, 10) : null;
    const last = groups.at(-1);
    if (last && last.day === day) last.items.push(item);
    else groups.push({ day, items: [item] });
  }
  return groups;
}
