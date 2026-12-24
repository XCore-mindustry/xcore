type Visit = { url?: string; referrer?: string; name?: string };

/** Account link codes, operation IDs and player searches are recorded as "***". */
const HIDDEN = ["code", "operation", "q"];
const hide = (url?: string) => url?.replace(/([?&])([^&#]*)/g, (pair, separator, parameter) => {
  // Parsed, because the site also reads "%63ode" as "code".
  const [name] = new URLSearchParams(parameter).keys();
  return HIDDEN.includes(name) ? `${separator}${name}=***` : pair;
});

let last: string | undefined;

/** Umami calls this with everything it is about to send; null sends nothing. */
export function beforeSend(type: string, payload: Visit): Visit | null {
  const visit = { ...payload, url: hide(payload.url), referrer: hide(payload.referrer) };
  if (type !== "event" || visit.name) return visit;
  // The search rewrites the address on every letter; hidden, those are all the same page.
  if (visit.url === last) return null;
  last = visit.url;
  return visit;
}
