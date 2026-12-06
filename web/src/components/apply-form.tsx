"use client";

import { useState, useSyncExternalStore, type FormEvent } from "react";
import { useRouter } from "next/navigation";
import type { Locale } from "@/i18n/config";
import { applyCopy, applyError, positionName, type ApplyCopy } from "@/i18n/apply";
import { glyph } from "@/content";
import { Glyph } from "./kit";

type Position = { key: string; min_age: number; require_game_account: boolean; scenarios: string[] };
type Check = { name: string; ok: boolean; hard: boolean; params?: Record<string, number> };
type Draft = {
  position: string;
  month: string;
  year: string;
  languages: string[];
  languagesOther: string;
  hoursPerWeek: string;
  motivation: string;
  experience: string;
  mindustry: string;
  scenarios: Record<string, string>;
  playsOverMonth: boolean;
  rulesAccepted: boolean;
};

// Per Discord account: someone else signing in on the same browser must not see these answers.
const draftKey = (account: string) => `xcore-apply-draft:${account}`;
const LANGUAGES = ["en", "ru", "uk", "be", "pl", "cs", "de", "es", "fr"];
const TIMEZONE = /^[A-Za-z][A-Za-z0-9_+-]*(\/[A-Za-z0-9_+-]+){0,2}$/;

/** As the server counts it: in the birth month the birthday has not come yet. */
const ageAt = (year: number, month: number, at = new Date()) =>
  at.getUTCFullYear() - year - (at.getUTCMonth() + 1 <= month ? 1 : 0);

async function post(body: object): Promise<{ ok?: true; error?: string; checks?: Check[] }> {
  try {
    const response = await fetch("/api/applications", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(body),
    });
    return await response.json();
  } catch {
    return { error: "unavailable" };
  }
}

export function CheckList({ t, checks }: { t: ApplyCopy; checks: Check[] }) {
  return (
    <ul className="cx-checks">
      {checks.map((c) => (
        <li key={c.name} data-ok={c.ok || undefined} data-hard={c.hard || undefined}>
          <Glyph c={c.ok ? glyph.ok : glyph.warning} />
          <span>{t.check[c.name]?.(c.params ?? {}) ?? c.name}</span>
          {!c.ok ? <small>{c.hard ? t.required : t.notRequired}</small> : null}
        </li>
      ))}
    </ul>
  );
}

type FormProps = {
  lang: Locale;
  account: string;
  csrf: string;
  positions: Position[];
  checks: Record<string, Check[]>;
  rulesUrl: string;
};

const never = () => () => {};
function readDraft(key: string): string | null {
  try {
    return localStorage.getItem(key);
  } catch {
    return null; // No storage: the form still works, it just forgets.
  }
}
function browserZone(): string {
  const zone = Intl.DateTimeFormat().resolvedOptions().timeZone;
  return zone && zone.length <= 64 && TIMEZONE.test(zone) ? zone : "UTC";
}

/** Drawn in the browser only: the draft and the time zone live there. */
export function ApplyForm(props: FormProps) {
  const saved = useSyncExternalStore(never, () => readDraft(draftKey(props.account)), () => undefined);
  const timezone = useSyncExternalStore(never, browserZone, () => "UTC");
  return saved === undefined ? null : <Form {...props} saved={saved} timezone={timezone} />;
}

function Form({ lang, account, csrf, positions, checks, rulesUrl, saved, timezone }: FormProps & { saved: string | null; timezone: string }) {
  const t = applyCopy(lang);
  const router = useRouter();
  const [draft, setDraft] = useState<Draft>(() => {
    const blank: Draft = {
    position: positions[0]?.key ?? "",
    month: "",
    year: "",
    languages: [],
    languagesOther: "",
    hoursPerWeek: "",
    motivation: "",
    experience: "",
    mindustry: "",
    scenarios: {},
      playsOverMonth: false,
      rulesAccepted: false,
    };
    try {
      const stored = JSON.parse(saved ?? "null");
      if (stored && typeof stored === "object" && !Array.isArray(stored))
      {
        // Only fields of the right type: an old or broken draft must not break the form.
        const kept = Object.fromEntries(
          Object.entries(blank).map(([k, v]) => [k, stored[k] !== null && typeof stored[k] === typeof v && Array.isArray(stored[k]) === Array.isArray(v) ? stored[k] : v]),
        ) as Draft;
        kept.languages = kept.languages.filter((l) => typeof l === "string");
        kept.scenarios = Object.fromEntries(Object.entries(kept.scenarios).filter(([, a]) => typeof a === "string"));
        return { ...kept, position: positions.some((p) => p.key === kept.position) ? kept.position : blank.position };
      }
    } catch {
      /* A broken draft starts over. */
    }
    return blank;
  });
  const [step, setStep] = useState<"form" | "review">("form");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [serverChecks, setServerChecks] = useState<Check[] | null>(null);


  const update = (change: Partial<Draft>) =>
    setDraft((d) => {
      const next = { ...d, ...change };
      try {
        localStorage.setItem(draftKey(account), JSON.stringify(next));
      } catch {
        /* Storage full or blocked. */
      }
      return next;
    });

  const position = positions.find((p) => p.key === draft.position) ?? positions[0];
  if (!position) return null;
  const game = position.require_game_account;
  const years = Array.from({ length: 70 }, (_, i) => new Date().getUTCFullYear() - 10 - i);
  const local: Check[] = [
    ...(draft.year && draft.month
      ? [{ name: "age", ok: ageAt(+draft.year, +draft.month) >= position.min_age, hard: true, params: { need: position.min_age } }]
      : []),
    ...(checks[position.key] ?? []),
    ...(game ? [{ name: "month", ok: draft.playsOverMonth, hard: true }] : []),
  ];
  const shown = serverChecks ?? local;
  const blocked = shown.some((c) => c.hard && !c.ok);

  function review(event: FormEvent) {
    event.preventDefault();
    // "required" accepts spaces; the server trims them away.
    const blank = [draft.motivation, ...position.scenarios.map((k) => draft.scenarios[k] ?? "")].some((a) => !a.trim());
    if (blank || (!draft.languages.length && !draft.languagesOther.trim())) {
      setError(t.errors["invalid-application"]);
      return;
    }
    setError("");
    setServerChecks(null);
    setStep("review");
    window.scrollTo({ top: 0 });
  }

  async function send() {
    setBusy(true);
    setError("");
    const result = await post({
      csrf,
      lang,
      application: {
        position: position.key,
        birthMonth: `${draft.year}-${draft.month.padStart(2, "0")}`,
        languages: draft.languages,
        languagesOther: draft.languagesOther,
        timezone,
        hoursPerWeek: Number(draft.hoursPerWeek),
        motivation: draft.motivation,
        experience: draft.experience,
        mindustry: draft.mindustry,
        scenarios: Object.fromEntries(position.scenarios.map((k) => [k, draft.scenarios[k] ?? ""])),
        rulesAccepted: draft.rulesAccepted,
        ...(game ? { playsOverMonth: draft.playsOverMonth } : {}),
      },
    });
    setBusy(false);
    if (result.ok) {
      try {
        localStorage.removeItem(draftKey(account));
      } catch {
        /* Nothing to clear. */
      }
      router.refresh();
    } else if (result.checks) setServerChecks(result.checks);
    else {
      const code = result.error ?? "unavailable";
      setError(applyError(t, code));
      // The application may be stored even so: the refreshed page shows its status. The draft stays.
      if (code === "applications-busy" || code === "unavailable") router.refresh();
    }
  }

  const months = Array.from({ length: 12 }, (_, i) => ({
    value: String(i + 1),
    name: new Intl.DateTimeFormat(lang, { month: "long", timeZone: "UTC" }).format(new Date(Date.UTC(2000, i, 1))),
  }));
  const answers: [string, string][] = [
    [t.motivation, draft.motivation],
    [t.experience, draft.experience],
    [t.mindustry, draft.mindustry],
    ...position.scenarios.map((k): [string, string] => [t.questions[k] ?? k, draft.scenarios[k] ?? ""]),
  ];

  if (step === "review")
    return (
      <div className="cx-apply">
        <div className="card cx-card-body">
          <h2 className="cx-apply-h">{t.checksTitle}</h2>
          <CheckList t={t} checks={shown} />
          <p className="muted">{t.checksHint}</p>
          {blocked ? <p role="alert">{t.blocked}</p> : null}
        </div>
        <div className="card cx-card-body">
          <h2 className="cx-apply-h">{t.reviewTitle}</h2>
          <dl className="cx-answers">
            <dt>{t.position}</dt>
            <dd>{positionName(t, position.key)}</dd>
            <dt>{t.birth}</dt>
            <dd>{`${months[+draft.month - 1]?.name ?? ""} ${draft.year}`}</dd>
            <dt>{t.languages}</dt>
            <dd>{[...draft.languages.map((l) => t.languageNames[l] ?? l), draft.languagesOther.trim()].filter(Boolean).join(", ")}</dd>
            <dt>{t.timezone}</dt>
            <dd>{timezone}</dd>
            <dt>{t.hoursPerWeek}</dt>
            <dd>{draft.hoursPerWeek}</dd>
            {answers.filter(([, a]) => a.trim()).map(([q, a]) => (
              <div key={q}>
                <dt>{q}</dt>
                <dd>{a}</dd>
              </div>
            ))}
          </dl>
        </div>
        {error ? <p className="cx-apply-error" role="alert">{error}</p> : null}
        <div className="cx-actions">
          <button className="btn-primary" type="button" onClick={send} disabled={busy || blocked}>
            <Glyph c={glyph.ok} />
            {busy ? t.sending : t.send}
          </button>
          <button className="btn" type="button" onClick={() => setStep("form")} disabled={busy}>
            <Glyph c={glyph.undo} />
            {t.back}
          </button>
        </div>
      </div>
    );

  return (
    <form className="cx-apply" onSubmit={review}>
      <p className="muted">{t.draft}</p>
      {positions.length > 1 ? (
        <div className="cx-field">
          <label htmlFor="apply-position">{t.position}</label>
          <select id="apply-position" value={position.key} onChange={(e) => update({ position: e.target.value })}>
            {positions.map((p) => (
              <option key={p.key} value={p.key}>{positionName(t, p.key)}</option>
            ))}
          </select>
        </div>
      ) : (
        <p className="cx-apply-h">{positionName(t, position.key)}</p>
      )}
      <fieldset className="cx-apply-row">
        <legend>{t.birth}</legend>
        <div className="cx-field">
          <label htmlFor="apply-month">{t.month}</label>
          <select id="apply-month" required value={draft.month} onChange={(e) => update({ month: e.target.value })}>
            <option value="" />
            {months.map((m) => (
              <option key={m.value} value={m.value}>{m.name}</option>
            ))}
          </select>
        </div>
        <div className="cx-field">
          <label htmlFor="apply-year">{t.year}</label>
          <select id="apply-year" required value={draft.year} onChange={(e) => update({ year: e.target.value })}>
            <option value="" />
            {years.map((y) => (
              <option key={y} value={y}>{y}</option>
            ))}
          </select>
        </div>
        <small className="muted">{t.birthHint}</small>
      </fieldset>
      <fieldset className="cx-apply-row">
        <legend>{t.languages}</legend>
        {LANGUAGES.map((code) => (
          <label key={code} className="cx-tick">
            <input
              type="checkbox"
              checked={draft.languages.includes(code)}
              onChange={(e) =>
                update({ languages: e.target.checked ? [...draft.languages, code] : draft.languages.filter((l) => l !== code) })
              }
            />
            {t.languageNames[code]}
          </label>
        ))}
        <div className="cx-field">
          <label htmlFor="apply-languages-other">{t.languagesOther}</label>
          <input id="apply-languages-other" maxLength={100} value={draft.languagesOther} onChange={(e) => update({ languagesOther: e.target.value })} />
        </div>
      </fieldset>
      <div className="cx-apply-row">
        <div className="cx-field">
          <label htmlFor="apply-timezone">{t.timezone}</label>
          <input id="apply-timezone" value={timezone} readOnly />
        </div>
        <div className="cx-field">
          <label htmlFor="apply-hours">{t.hoursPerWeek}</label>
          <input
            id="apply-hours"
            type="number"
            inputMode="numeric"
            min={1}
            max={168}
            step={1}
            required
            value={draft.hoursPerWeek}
            onChange={(e) => update({ hoursPerWeek: e.target.value })}
          />
        </div>
      </div>
      <Text id="motivation" label={t.motivation} max={2000} required value={draft.motivation} onChange={(v) => update({ motivation: v })} />
      <Text id="experience" label={`${t.experience} (${t.optional})`} max={1500} value={draft.experience} onChange={(v) => update({ experience: v })} />
      <Text id="mindustry" label={`${t.mindustry} (${t.optional})`} max={1500} value={draft.mindustry} onChange={(v) => update({ mindustry: v })} />
      {position.scenarios.length ? (
        <fieldset className="cx-apply-col">
          <legend>{t.situations}</legend>
          <p className="muted">{t.situationsHint}</p>
          {position.scenarios.map((k) => (
            <Text
              key={k}
              id={`scenario-${k}`}
              label={t.questions[k] ?? k}
              max={1000}
              required
              value={draft.scenarios[k] ?? ""}
              onChange={(v) => update({ scenarios: { ...draft.scenarios, [k]: v } })}
            />
          ))}
        </fieldset>
      ) : null}
      {game ? (
        <label className="cx-tick">
          <input type="checkbox" checked={draft.playsOverMonth} onChange={(e) => update({ playsOverMonth: e.target.checked })} />
          {t.playsOverMonth}
        </label>
      ) : null}
      <div className="cx-apply-row">
        <label className="cx-tick">
          <input type="checkbox" required checked={draft.rulesAccepted} onChange={(e) => update({ rulesAccepted: e.target.checked })} />
          {t.rules}
        </label>
        <a className="text-link" href={rulesUrl} target="_blank" rel="noreferrer">
          {t.rulesLink}
        </a>
      </div>
      {error ? <p className="cx-apply-error" role="alert">{error}</p> : null}
      <div className="cx-actions">
        <button className="btn-primary" type="submit">
          {t.next}
          <Glyph c={glyph.right} />
        </button>
      </div>
    </form>
  );
}

function Text({
  id,
  label,
  max,
  required = false,
  value,
  onChange,
}: {
  id: string;
  label: string;
  max: number;
  required?: boolean;
  value: string;
  onChange: (value: string) => void;
}) {
  return (
    <div className="cx-field cx-field-wide">
      <label htmlFor={`apply-${id}`}>{label}</label>
      <textarea id={`apply-${id}`} rows={5} maxLength={max} required={required} value={value} onChange={(e) => onChange(e.target.value)} />
      <small className="muted" aria-live="polite">{`${value.length} / ${max}`}</small>
    </div>
  );
}

export function ResendButton({ lang, csrf, submissionId }: { lang: Locale; csrf: string; submissionId: string }) {
  const t = applyCopy(lang);
  const router = useRouter();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  return (
    <div className="cx-actions">
      <button
        className="btn-primary"
        type="button"
        disabled={busy}
        onClick={async () => {
          setBusy(true);
          setError("");
          const result = await post({ csrf, lang, resend: submissionId });
          setBusy(false);
          if (result.ok) router.refresh();
          else setError(applyError(t, result.error ?? "unavailable"));
        }}
      >
        <Glyph c={glyph.undo} />
        {t.resend}
      </button>
      {error ? <span className="cx-apply-error" role="alert">{error}</span> : null}
    </div>
  );
}
