import { dehydrate, hydrate, type DehydratedState } from '@tanstack/react-query';
import { useSyncExternalStore } from 'react';
import { api, ApiError, notReached, queries, reach, refreshAll } from './api';

/**
 * Two things stay on the phone: the last data he saw, and entries that could not be sent yet.
 * Each entry has its own key, and the server saves a key only once, so sending twice is safe.
 */
const DATA = 'last-data', QUEUE = 'to-send', KEEP_DAYS = 30;
const SKIP = ['health', 'safety', 'notices', 'backup'];

type Entry = { clientKey: string; amountPaise: number; why?: string; [field: string]: unknown };
type State = { offline: boolean; waiting: number; refused: { clientKey: string; amountPaise: number; why: string }[] };

const read = <T>(key: string, other: T): T => { try { return (JSON.parse(localStorage.getItem(key) ?? 'null') as T) ?? other; } catch { return other; } };
const write = (key: string, value: unknown) => { try { localStorage.setItem(key, JSON.stringify(value)); return true; } catch { return false; } };

let offline = false;
let state: State = { offline: false, waiting: 0, refused: [] };
const listeners = new Set<() => void>();
const changed = () => {
  const queue = read<Entry[]>(QUEUE, []);
  state = { offline, waiting: queue.filter((e) => !e.why).length, refused: queue.flatMap((e) => (e.why ? [{ clientKey: e.clientKey, amountPaise: e.amountPaise, why: e.why }] : [])) };
  listeners.forEach((l) => l());
};
export const useOffline = () => useSyncExternalStore((l) => { listeners.add(l); return () => listeners.delete(l); }, () => state);

export function sendLater(entry: Entry | Record<string, unknown>) {
  if (!write(QUEUE, [...read<Entry[]>(QUEUE, []), entry])) throw new ApiError(0, 'FULL', 'This phone has no space to keep it. Try again when you are online.');
  changed();
  setTimeout(() => void sendWaiting(), 2000); // maybe only one call was lost
}

/** He saw why it was refused. */
export function forget(clientKey: string) {
  write(QUEUE, read<Entry[]>(QUEUE, []).filter((e) => e.clientKey !== clientKey));
  changed();
}

/** After a reset: old entries must not come back, and old numbers must not show. */
export function clearPhone() {
  for (const key of [DATA, QUEUE, 'last-account', 'coin-seen']) localStorage.removeItem(key);
  queries.removeQueries({ predicate: (q) => !['me', 'health'].includes(String(q.queryKey[0])), type: 'inactive' });
  changed();
}

let sending = false;
export async function sendWaiting() {
  if (sending || !read<Entry[]>(QUEUE, []).some((e) => !e.why)) return;
  sending = true;
  let saved = false;
  try {
    for (const entry of read<Entry[]>(QUEUE, []).filter((e) => !e.why)) {
      try {
        await api('/transactions', 'POST', entry);
        forget(entry.clientKey);
        saved = true;
      } catch (e) {
        // Not reached, or logged out: it stays and goes later. Anything else will not get better by itself.
        if (notReached(e) || !(e instanceof ApiError) || [401, 403, 429, 500].includes(e.status)) break;
        write(QUEUE, read<Entry[]>(QUEUE, []).map((q) => (q.clientKey === entry.clientKey ? { ...q, why: e.message } : q)));
        changed();
      }
    }
  } finally {
    sending = false;
  }
  if (saved) await refreshAll();
}

export function startOffline() {
  const last = read<{ at: number; state: DehydratedState } | null>(DATA, null);
  if (last && Date.now() - last.at < KEEP_DAYS * 86_400_000) {
    hydrate(queries, last.state);
    void queries.invalidateQueries({ refetchType: 'none' }); // shown at once, but always read again
  }
  let timer: ReturnType<typeof setTimeout> | undefined;
  queries.getQueryCache().subscribe((event) => {
    if (event.type !== 'updated' || event.action.type !== 'success') return;
    clearTimeout(timer);
    timer = setTimeout(() => {
      // Logged out: nothing of his money stays on this phone.
      if (queries.getQueryData(['me']) === null) { queries.removeQueries({ predicate: (q) => q.queryKey[0] !== 'me' }); localStorage.removeItem(DATA); return; }
      write(DATA, { at: Date.now(), state: dehydrate(queries, { shouldDehydrateQuery: (q) => q.state.status === 'success' && !SKIP.includes(String(q.queryKey[0])) }) });
    }, 300);
  });
  reach.tell = (reached) => {
    if (offline === !reached) return;
    offline = !reached;
    changed();
    if (reached) void sendWaiting();
  };
  const tryNow = () => { if (document.visibilityState === 'visible') void sendWaiting(); };
  window.addEventListener('online', () => { void sendWaiting(); void refreshAll(); });
  window.addEventListener('offline', () => reach.tell(false));
  document.addEventListener('visibilitychange', tryNow);
  setInterval(tryNow, 30_000);
  changed();
  tryNow();
}
