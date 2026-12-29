import { useQuery } from '@tanstack/react-query';
import { api } from './api';

export type LineKind = 'BILL' | 'EMI' | 'CARD' | 'SIP' | 'GOAL' | 'COST' | 'SAVE' | 'INVEST';
/** One thing a salary is for. ref: the bill, loan, card, fund, goal, cost, or part of his own. */
export type PayLine = { kind: LineKind; ref: number | null; name: string; icon: string; due: string | null; amount: number };
/** One of amount and percent is null. */
export type Rule = { id: number | null; kind: LineKind; ref: number | null; name: string | null; amount: number | null; percent: number | null };
export type SplitPart = {
  kind: LineKind; ref: number | null; name: string; icon: string; amountPaise: number; rule: Rule | null; autoPaise: number | null;
  neededPaise: number | null; savedPaise: number | null; targetPaise: number | null; by: string | null; fitPaise: number;
};
export type SplitPlan = {
  salaryPaise: number; gonePaise: number; from: string; until: string; must: PayLine[]; mustPaise: number; sips: PayLine[]; sipsPaise: number; parts: SplitPart[]; partsPaise: number;
  days: number; poolPaise: number; aDayPaise: number; extraPaise: number; tooMuchPaise: number; usualADayPaise: number | null;
};
export type MonthPart = { id: number; kind: LineKind; ref: number | null; name: string; icon: string; due: string | null; amountPaise: number; done: boolean };
export type PayMonth = {
  id: number; from: string; until: string; day: number; days: number; daysLeft: number; salaryPaise: number; gonePaise: number; parts: MonthPart[]; poolPaise: number; spentPaise: number; intoPotPaise: number;
  leftPaise: number; safePaise: number; limitPaise: number; spentTodayPaise: number; nextDays: boolean; lastDays: boolean; fresh: MonthPart[];
};
export type PastMonth = { id: number; from: string; until: string; salaryPaise: number; poolPaise: number; spentPaise: number; intoPotPaise: number; unusedPaise: number; savedPaise: number; notDonePaise: number };
export type PayDay = {
  state: 'NO_SALARY' | 'WAITING' | 'CAME' | 'RUNNING'; salary: { billId: number; name: string; amountPaise: number; date: string; inDays: number } | null;
  came: { txnId: number; amountPaise: number; date: string; account: string } | null; plan: SplitPlan | null; month: PayMonth | null; last: PastMonth | null; nextDays: boolean; balancePaise: number;
};
export type Start = { source: 'ENTRY' | 'TYPED' | 'BALANCE'; txnId?: number; amountPaise: number; nextDays: boolean };

export const usePayDay = () => useQuery({ queryKey: ['payday'], queryFn: () => api<PayDay>('/payday') });
export const useSplit = () => useQuery({ queryKey: ['payday', 'split'], queryFn: () => api<SplitPlan>('/payday/split') });
export const usePast = () => useQuery({ queryKey: ['payday', 'past'], queryFn: () => api<PastMonth[]>('/payday/past') });

/** Things that must be paid. He cannot make them smaller here. */
export const mustPay = (kind: LineKind) => kind === 'BILL' || kind === 'EMI' || kind === 'CARD';
/** He decides how much, and ticks it off himself. */
export const isHis = (kind: LineKind) => !mustPay(kind) && kind !== 'SIP';

/** Whole rupees, down. The same as rules/SalarySplit.java. */
const wholeDown = (paise: number) => Math.floor(paise / 100) * 100;
export const ofSalary = (salary: number, percent: number) => wholeDown(Math.floor((salary * percent) / 100));

/** What a day gets when his parts are these. The same sum as rules/SalarySplit.java, so he sees it while he types. */
export function daily(plan: Pick<SplitPlan, 'salaryPaise' | 'gonePaise' | 'mustPaise' | 'sipsPaise' | 'days'>, parts: number) {
  const rest = plan.salaryPaise - plan.gonePaise - plan.mustPaise - plan.sipsPaise - parts;
  const pool = Math.max(0, rest);
  return { pool, aDay: wholeDown(Math.floor(pool / plan.days)), tooMuch: Math.max(0, -rest) };
}

/** Whole percents that add up to 100. The parts that lost most by rounding down get one more. */
export function shares(amounts: number[]): number[] {
  const all = amounts.reduce((s, a) => s + a, 0);
  if (all <= 0) return amounts.map(() => 0);
  const down = amounts.map((a) => Math.floor((a * 100) / all));
  const missing = 100 - down.reduce((s, d) => s + d, 0);
  const order = amounts.map((a, i) => ({ i, lost: (a * 100) % all })).sort((a, b) => b.lost - a.lost).slice(0, missing);
  return down.map((d, i) => d + (order.some((o) => o.i === i) ? 1 : 0));
}

/** Where a part of the salary goes, for the bar on the violet card. */
export type Group = 'Must' | 'Save' | 'Invest' | 'Spend';
export const GROUPS: { name: Group; colour: string }[] = [{ name: 'Must', colour: '#FFFFFF' }, { name: 'Save', colour: '#B9A6FF' }, { name: 'Invest', colour: '#7FD6FF' }, { name: 'Spend', colour: '#FFD166' }];
export const groupOf = (kind: LineKind): Group => (mustPay(kind) ? 'Must' : kind === 'SIP' || kind === 'INVEST' ? 'Invest' : 'Save');

/** What to put aside for 3 months without a salary, up to a whole ₹1,000. */
export const emergencyTarget = (plan: SplitPlan) => Math.ceil((3 * (plan.mustPaise + (plan.usualADayPaise ?? plan.aDayPaise) * 30)) / 1000_00) * 1000_00;

export const startMonth = (b: Start) => api('/payday/start', 'POST', b);
export const undoMonth = () => api('/payday/undo', 'POST');
