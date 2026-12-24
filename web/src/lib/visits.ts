type Visit = { url?: string; referrer?: string; name?: string };

/** Account link codes, operation IDs and player searches are recorded as "***". */
const hide = (url?: string) => url?.replace(/([?&](?:code|operation|q)=)[^&#]*/g, "$1***");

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
