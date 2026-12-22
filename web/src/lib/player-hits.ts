/** What /api/players answers: public fields only, shared by the route and the quick search. */
export type PlayerHit = { pid: number; nickname: string; username: string | null; online: boolean };
export type PlayerHits = { items: PlayerHit[]; total: number };

/** One letter matches half the players; a digit may already be a whole player ID. */
export const worthSearching = (query: string) => query.length > 1 || /^\d$/.test(query);
