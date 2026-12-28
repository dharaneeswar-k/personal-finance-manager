import { useQuery } from '@tanstack/react-query';
import { api } from './api';

export type HoldingType = 'FD' | 'STOCK' | 'FUND' | 'GOLD';
export type Holding = { id: number; type: HoldingType; name: string; detail: string; putInPaise: number; valuePaise: number };
export type Fd = {
  id: number; name: string; accountId: number; amountPaise: number; rate: number; months: number; startDate: string; maturityDate: string; valuePaise: number;
  maturityPaise: number; barPercent: number; bankMaturityPaise: number | null; interestPaidOut: boolean; remind: boolean; matured: boolean;
};
export type Investments = {
  worthPaise: number; putInPaise: number; profitPaise: number; pricesFrom: string | null;
  groups: { type: HoldingType; icon: string; label: string; putInPaise: number; valuePaise: number; percent: number }[];
  comingUp: { id: number; name: string; date: string; amountPaise: number; inDays: number }[];
  fixedDeposits: Fd[]; holdings: Holding[]; notPlacedPaise: number;
  priceQuestions: { id: number; name: string; before: number; now: number; date: string }[];
  gold?: GoldNow[]; // not in data the phone kept from before
};
/** One gram and all he has gained since that day. */
export type GoldMove = { span: 'DAY' | 'WEEK' | 'MONTH'; from: string; percent: number; gramPaise: number; worthPaise: number };
export type GoldNow = { id: number; purity: number; gramPaise: number; follows: boolean; day: GoldMove | null };
/** follows: false when he must type today's price once. percent and funds: since he typed it, null before the next market day. */
export type Gold = {
  follows: boolean; typed: number; typedOn: string; percent: number | null; funds: number; day: string; typeAgain: boolean; moves: GoldMove[]; line: { date: string; amountPaise: number }[];
};
export type HoldingDetail = {
  holding: Holding; quantity: number; averagePrice: number; price: number | null; priceDate: string | null; priceTyped: boolean; priceOld: boolean;
  sip: { amountPaise: number; day: number; accountId: number; nextDue: string; inDays: number; unitsGuess: number | null } | null;
  lots: { date: string; quantity: number; costPaise: number }[]; sales: { date: string; quantity: number; receivedPaise: number; profitPaise: number }[];
  gold?: Gold | null;
};
/** needsPaise: only when it comes within a week and the bank has too little for it and the SIPs before it. */
export type SipLine = {
  id: number; name: string; amountPaise: number; day: number; account: string; accountPaise: number; needsPaise: number | null; nextDue: string; inDays: number;
  unitsGuess: number | null; putInPaise: number; valuePaise: number;
};
export type Sips = { perMonthPaise: number; items: SipLine[] };
export type Scheme = { code: string; name: string; nav: number; date: string };

export const useInvestments = () => useQuery({ queryKey: ['investments'], queryFn: () => api<Investments>('/investments') });

export const useSips = () => useQuery({ queryKey: ['investments', 'sips'], queryFn: () => api<Sips>('/investments/sips') });

/** Same sum as the server, so the card changes while he types. The server's own sum is what gets saved. */
export const fdMaturity = (paise: number, rate: number, months: number) => Math.round(paise * Math.pow(1 + rate / 400, months / 3));

/** FD values are shown in whole rupees, as in the design. */
export const whole = (paise: number) => Math.round(paise / 100) * 100;

/** Started on the 31st: the last day of the month when it has no 31st. */
export function maturityDate(start: string, months: number): string {
  const [y, m, d] = start.split('-').map(Number) as [number, number, number];
  const last = new Date(Date.UTC(y, m + months, 0)).getUTCDate();
  return new Date(Date.UTC(y, m - 1 + months, Math.min(d, last))).toISOString().slice(0, 10);
}
