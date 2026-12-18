import { modes, type ModeId } from "@/content";

/** Name fragments that tell which mode a server runs, checked in order. */
const patterns: [RegExp, ModeId][] = [
  [/hex/i, "hexed"],
  [/rvb|red.?vs.?blue/i, "rvb"],
  [/pvp/i, "pvp"],
  [/siege/i, "siege"],
  [/attack/i, "attack"],
  [/surv/i, "surv"],
  [/event/i, "event"],
  [/lab|quad|exp/i, "lab"],
];

/**
 * The landing's mode a live server belongs to, from its configured name and then the mode it
 * reports, so its card takes that mode's colour and glyph. Null for a server no pattern names.
 */
export function serverMode(name: string, mode: string | null) {
  for (const text of [name, mode ?? ""]) {
    const id = patterns.find(([pattern]) => pattern.test(text))?.[1];
    if (id) return modes.find((m) => m.id === id) ?? null;
  }
  return null;
}
