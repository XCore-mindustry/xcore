import { Suspense } from "react";
import { notFound } from "next/navigation";
import { hasLocale, type Locale } from "@/i18n/config";
import { communityCopy } from "@/i18n/community";
import { applyCopy, positionName, type ApplyCopy } from "@/i18n/apply";
import { CommunityWindow, DataUnavailable, Notice, SignIn, WindowLoading } from "@/components/community";
import { Band } from "@/components/kit";
import { ApplyForm, ResendButton } from "@/components/apply-form";
import { links } from "@/content";
import { getSession } from "@/lib/server/session";
import { oauthConfigured } from "@/lib/server/oauth";
import {
  canApply,
  getApplicationSettings,
  getStatus,
  requirements,
  type Position,
  type Status,
} from "@/lib/server/applications";

export const metadata = {
  title: "XCore — Staff applications",
  robots: { index: false, follow: false },
};

const day = (iso: string, lang: Locale) =>
  new Intl.DateTimeFormat(lang, { dateStyle: "long", timeZone: "UTC" }).format(new Date(iso));

function Requirements({ t, positions }: { t: ApplyCopy; positions: Position[] }) {
  return (
    <div className="card">
      <Band as="h2" title={t.requirements} />
      <div className="cx-card-body">
        {positions.map((p) => {
          const game = p.require_game_account;
          const items = [
            t.req.age({ need: p.min_age }),
            game && t.req.account,
            game && p.min_hours > 0 && t.req.hours({ need: p.min_hours }),
            game && p.min_days > 0 && t.req.days({ need: p.min_days }),
            p.min_guild_days > 0 && t.req.guildDays({ need: p.min_guild_days }),
            game && t.req.clean,
          ].filter(Boolean);
          return (
            <section key={p.key}>
              <h3 className="cx-apply-h">{positionName(t, p.key)}</h3>
              <ul className="cx-reqs">
                {items.map((item) => (
                  <li key={String(item)}>{item}</li>
                ))}
              </ul>
            </section>
          );
        })}
      </div>
    </div>
  );
}

function StatusNotice({ t, lang, status, csrf }: { t: ApplyCopy; lang: Locale; status: Status; csrf: string }) {
  const retry = "retryAt" in status && status.retryAt ? t.retryAt({ date: day(status.retryAt, lang) }) : null;
  switch (status.state) {
    case "sent":
      return <Notice>{t.status.sent}</Notice>;
    case "undelivered":
      return (
        <Notice error>
          {t.status.undelivered}
          <ResendButton lang={lang} csrf={csrf} submissionId={status.submissionId} />
        </Notice>
      );
    case "refused":
      return (
        <Notice error>
          <p>{t.status.refused({ reason: t.refusedReasons[status.reason] ?? t.refusedReasons.requirements })}</p>
          {status.retryAt ? <p>{t.refusedRetryAt({ date: day(status.retryAt, lang) })}</p> : null}
        </Notice>
      );
    case "rejected":
      return (
        <Notice error>
          <p>{t.status.rejected({ number: status.number, reason: t.rejectReasons[status.reason ?? ""] ?? t.rejectReasons.other })}</p>
          {status.text ? <blockquote className="cx-quote">{status.text}</blockquote> : null}
          {retry ? <p>{retry}</p> : null}
        </Notice>
      );
    case "accepted":
      return (
        <Notice success>
          <p>{t.status.accepted({ number: status.number })}</p>
          {status.text ? <blockquote className="cx-quote">{status.text}</blockquote> : null}
        </Notice>
      );
    default:
      return <Notice>{t.status[status.state]({ number: status.number })}</Notice>;
  }
}

async function Apply({ lang }: { lang: Locale }) {
  const t = applyCopy(lang);
  const data = await Promise.all([getApplicationSettings(), getSession()]).catch(() => null);
  if (!data)
    return (
      <CommunityWindow title={t.title}>
        <DataUnavailable lang={lang} />
      </CommunityWindow>
    );
  const [settings, session] = data;
  const open = settings.enabled ? settings.positions.filter((p) => p.open) : [];
  if (!session)
    return (
      <CommunityWindow title={t.title} description={t.intro}>
        {open.length ? <Requirements t={t} positions={open} /> : <Notice>{t.closed}</Notice>}
        {/* Also while closed: an applicant comes back to see the status. */}
        <div className="card cx-signin">
          <p>{open.length ? t.signIn : t.signInStatus}</p>
          {oauthConfigured() ? (
            <SignIn lang={lang} returnTo={`/${lang}/apply`} />
          ) : (
            <Notice>{communityCopy(lang).loginUnavailable}</Notice>
          )}
        </div>
      </CommunityWindow>
    );
  const status = await getStatus(session.discordId).catch(() => undefined);
  if (status === undefined)
    return (
      <CommunityWindow title={t.title}>
        <DataUnavailable lang={lang} />
      </CommunityWindow>
    );
  // Read only when the form shows, and a failure here still leaves the status on the page.
  const checks =
    canApply(status) && open.length > 0
      ? await Promise.all(open.map(async (p) => [p.key, await requirements(session.discordId, p)] as const)).catch(() => null)
      : [];
  const formOpen = canApply(status) && open.length > 0 && checks !== null;
  return (
    <CommunityWindow title={t.title} description={t.intro}>
      {status ? <StatusNotice t={t} lang={lang} status={status} csrf={session.csrf} /> : null}
      {!open.length && canApply(status) ? <Notice>{t.closed}</Notice> : null}
      {checks === null ? <DataUnavailable lang={lang} /> : null}
      {formOpen ? (
        <>
          <Requirements t={t} positions={open} />
          <ApplyForm
            lang={lang}
            account={session.discordId}
            csrf={session.csrf}
            positions={open.map(({ key, min_age, require_game_account, scenarios }) => ({
              key,
              min_age,
              require_game_account,
              scenarios,
            }))}
            checks={Object.fromEntries(checks ?? [])}
            rulesUrl={links.discord}
          />
        </>
      ) : null}
    </CommunityWindow>
  );
}

export default async function Page({ params }: PageProps<"/[lang]/apply">) {
  const { lang } = await params;
  if (!hasLocale(lang)) notFound();
  return (
    <Suspense fallback={<WindowLoading label={communityCopy(lang).loading} />}>
      <Apply lang={lang} />
    </Suspense>
  );
}
