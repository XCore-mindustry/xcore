"use client";
import { useEffect, useSyncExternalStore } from "react";

/** Profiles this browser opened lately. They stay in localStorage and are never sent anywhere. */
export type RecentPlayer = { pid: number; nickname: string };

const KEY = "xcore:recent-players";
const LIMIT = 5;
const EMPTY: RecentPlayer[] = [];
const listeners = new Set<() => void>();
let raw: string | null = null;
let recent = EMPTY;

function parse(value: string | null): RecentPlayer[] {
  try {
    const list: unknown = JSON.parse(value ?? "[]");
    if (!Array.isArray(list)) return EMPTY;
    return list
      .filter((p): p is RecentPlayer => Number.isSafeInteger(p?.pid) && typeof p?.nickname === "string")
      .slice(0, LIMIT);
  } catch {
    return EMPTY;
  }
}

function read(): RecentPlayer[] {
  let value: string | null = null;
  try {
    value = localStorage.getItem(KEY);
  } catch {
    // Storage is blocked: the list is simply empty.
  }
  // useSyncExternalStore needs the same array until the stored text changes.
  if (value !== raw) {
    raw = value;
    recent = parse(value);
  }
  return recent;
}

function write(list: RecentPlayer[]) {
  try {
    if (list.length) localStorage.setItem(KEY, JSON.stringify(list));
    else localStorage.removeItem(KEY);
  } catch {
    return;
  }
  listeners.forEach((listener) => listener());
}

function subscribe(listener: () => void) {
  listeners.add(listener);
  window.addEventListener("storage", listener);
  return () => {
    listeners.delete(listener);
    window.removeEventListener("storage", listener);
  };
}

export const useRecentPlayers = () => useSyncExternalStore(subscribe, read, () => EMPTY);
export const clearRecentPlayers = () => write([]);

/** Put on a profile page: opening it moves the player to the front of the list. */
export function RememberPlayer({ pid, nickname }: RecentPlayer) {
  useEffect(() => {
    write([{ pid, nickname }, ...read().filter((p) => p.pid !== pid)].slice(0, LIMIT));
  }, [pid, nickname]);
  return null;
}
