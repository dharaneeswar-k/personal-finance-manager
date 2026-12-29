import { hashKey, QueryClient, type QueryKey } from '@tanstack/react-query';
import type { Due } from './dues';
import type { Budget } from './plan';

export class ApiError extends Error {
  constructor(public status: number, public code: string, message: string) {
    super(message);
  }
}

const cookie = (name: string) => document.cookie.split('; ').find((c) => c.startsWith(`${name}=`))?.slice(name.length + 1);

/** Set by lib/offline: hears after every call if the server was reached. */
export const reach = { tell: (_reached: boolean) => {} };
/** No answer from the server, so trying again later makes sense. */
export const notReached = (e: unknown) => e instanceof ApiError && [0, 502, 503, 504].includes(e.status);

export const api = <T = void>(path: string, method = 'GET', body?: unknown): Promise<T> => call<T>(`/api${path}`, method, body);
/** Spring Security's own addresses for passkeys are not under /api. */
export const passkeyApi = <T>(path: string, body?: unknown): Promise<T> => call<T>(path, 'POST', body);
/** A form with a file in it. */
export const send = <T = void>(path: string, form: FormData): Promise<T> => call<T>(`/api${path}`, 'POST', form);

/** The answer is a file. Its name comes from the server. */
export async function sendForFile(path: string, body: unknown): Promise<File> {
  const res = await ask(`/api${path}`, 'POST', body);
  if (!res.ok) await read(res, path);
  const name = /filename="?([^";]+)/.exec(res.headers.get('content-disposition') ?? '')?.[1] ?? 'money.moneybackup';
  return new File([await res.blob()], name, { type: 'application/octet-stream' });
}

const call = async <T>(path: string, method: string, body?: unknown): Promise<T> => read<T>(await ask(path, method, body), path);

async function ask(path: string, method: string, body?: unknown): Promise<Response> {
  const headers: Record<string, string> = { 'ngrok-skip-browser-warning': '1' }; // else a free ngrok link can answer with its own page
  const isForm = body instanceof FormData;
  if (body !== undefined && !isForm) headers['content-type'] = 'application/json';
  const token = cookie('XSRF-TOKEN');
  if (token && method !== 'GET') headers['x-xsrf-token'] = decodeURIComponent(token);
  try {
    return await fetch(path, { method, headers, body: isForm ? body : body === undefined ? undefined : JSON.stringify(body) });
  } catch {
    reach.tell(false);
    throw new ApiError(0, 'OFFLINE', 'You are offline. Check your connection, then try again.');
  }
}

async function read<T>(res: Response, path: string): Promise<T> {
  const text = await res.text();
  // A page instead of data comes from something in between (a tunnel, a Wi-Fi login), not from our server.
  const wrongPage = res.ok && !!res.headers.get('content-type')?.includes('text/html');
  reach.tell(!wrongPage && ![502, 503, 504].includes(res.status));
  if (wrongPage) throw new ApiError(0, 'OFFLINE', 'The app could not reach your server. Try again in a minute.');
  if (res.ok) return (text ? JSON.parse(text) : undefined) as T;
  let error = { code: 'SERVER', message: 'The server did not answer. Try again in a minute.' };
  try {
    const parsed = JSON.parse(text);
    if (parsed.message) error = parsed;
  } catch { /* not our error shape */ }
  if (res.status === 401 && error.code === 'LOGIN_NEEDED' && path !== '/api/auth/me') queries.setQueryData(['me'], null);
  throw new ApiError(res.status, error.code, error.message);
}

export const queries = new QueryClient({
  defaultOptions: { queries: { staleTime: 10_000, networkMode: 'always', refetchOnReconnect: true, retry: (n, e) => n < 1 && !(e instanceof ApiError && e.status >= 400 && e.status < 500) } },
});

/**
 * Any saved change can move many numbers, so everything is read again, also screens he is about to go back to.
 * Wait for this before leaving a form, so the next screen never shows old amounts.
 */
export const refreshAll = (gone?: QueryKey) =>
  queries.invalidateQueries({ refetchType: 'all', predicate: (q) => !['me', 'health', 'entry'].includes(String(q.queryKey[0])) && hashKey(q.queryKey) !== (gone && hashKey(gone)) });

export const newKey = () =>
  Array.from(crypto.getRandomValues(new Uint8Array(16)), (b) => b.toString(16).padStart(2, '0')).join('');

export type HomeData = {
  name: string;
  date: string;
  today: { limitSet: boolean; leftPaise: number; spentPaise: number; limitPaise: number; overPaise: number };
  month: { incomePaise: number; spentPaise: number; savedPaise: number };
  undiyal: { started: boolean; totalPaise: number; yesterdayPaise: number | null };
  toCheckCount: number;
  unread: number;
  /** Both can be missing in the last data that an older version of the app kept on the phone. */
  ask?: { kind: 'SETUP' | 'SALARY' | 'ARRIVED' | 'SPLIT'; billId: number | null; name: string | null; amountPaise: number | null } | null;
  payNext?: Due[];
  budgets: Budget[];
  accounts: { totalPaise: number; items: { id: number; name: string; balancePaise: number }[] };
  recent: { id: number; name: string; when: string; account: string; amountPaise: number }[];
};
export type Account = { id: number; name: string; type: 'BANK' | 'CASH' | 'CARD' | 'WALLET' | 'INVESTMENT'; openingBalancePaise: number; balancePaise: number; active: boolean; bankSms: boolean; lastDigits: string | null; bankOffPaise: number | null };
export type Category = { id: number; name: string; kind: 'EXPENSE' | 'INCOME'; icon: string; colour: string; countsInDailyLimit: boolean; active: boolean; uses: number };
export type Favourite = { id: number; name: string; amountPaise: number; categoryId: number; accountId: number };
export type TxnType = 'EXPENSE' | 'INCOME' | 'TRANSFER_OUT' | 'TRANSFER_IN' | 'REFUND' | 'LENT' | 'BORROWED' | 'REPAYMENT_IN' | 'REPAYMENT_OUT';
export type Part = { categoryId: number; category: string; amountPaise: number };
export type Txn = {
  id: number; type: TxnType; status: string; name: string; amountPaise: number; date: string; at: string; accountId: number; account: string;
  toAccountId: number | null; toAccount: string | null; categoryId: number | null; category: string | null;
  merchant: string | null; note: string | null; refundOf: number | null; parts: Part[];
};
export type ToCheck = {
  payments: { entry: Txn; maybeSame: Txn | null; maybeTransfer: Txn | null }[];
  messages: { id: number; bank: string; text: string | null; receivedAt: string }[];
};
export type SmsSetup = { ready: boolean; lastUsedAt: string | null; lastResult: string | null };
export type Rule = { id: number; shop: string; category: string };
export type HistoryPage = { days: { date: string; spentPaise: number; items: Txn[] }[]; next: string | null };
export type PotData = {
  started: boolean; totalPaise: number; yesterdayPaise: number | null;
  today: { date: string; limitPaise: number; spentPaise: number };
  days: { date: string; limitPaise: number; spentPaise: number; changePaise: number; overPaise: number; movedOutPaise: number }[];
};
export type Settings = { monthStartDay: number; overspendUsesUndiyal: boolean; dailyLimitPaise: number | null };
