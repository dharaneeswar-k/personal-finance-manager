import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import { api, type Txn } from './api';

/* Every sum about a loan is made by the server (rules/LoanPlan.java). Here are only its shapes, and words for them. */

export type LoanKind = 'PRODUCT' | 'PERSONAL' | 'VEHICLE' | 'HOME' | 'EDUCATION' | 'GOLD' | 'CARD' | 'OTHER';
export const KINDS: { id: LoanKind; name: string }[] = [
  { id: 'PRODUCT', name: 'Phone or item' }, { id: 'PERSONAL', name: 'Personal' }, { id: 'VEHICLE', name: 'Bike or car' }, { id: 'HOME', name: 'Home' },
  { id: 'EDUCATION', name: 'Education' }, { id: 'GOLD', name: 'Gold' }, { id: 'CARD', name: 'Card EMI' }, { id: 'OTHER', name: 'Other' },
];

/** late: how many EMIs are past their day. missingPaise: what the bank is short, only within a week. */
export type NextEmi = { number: number; due: string; inDays: number; amountPaise: number; interestPaise: number; principalPaise: number; late: number; missingPaise: number | null; maybePaid: Txn | null };
/** next is null when the loan is over. */
export type Loan = {
  id: number; name: string; kind: LoanKind; icon: string; accountId: number; account: string; onCard: boolean; amountPaise: number; rate: number; floating: boolean;
  paid: number; total: number; leftPaise: number; barPercent: number; interestLeftPaise: number; endsOn: string; next: NextEmi | null; overOn: string | null;
};
export type Loans = { perMonthPaise: number; leftPaise: number; interestLeftPaise: number; freeOn: string | null; open: Loan[]; over: Loan[] };

/** One EMI of the table, in paise. */
export type Month = { number: number; due: string; pay: number; interest: number; principal: number; left: number; rate: number };
export type Keep = 'EMI' | 'MONTHS';
export type LoanEvent = { id: number; kind: 'PART' | 'RATE' | 'EMI' | 'LEFT' | 'CLOSE'; date: string; amountPaise: number; rate: number | null; keep: Keep; chargePaise: number; savedPaise: number; fewer: number };
export type Close = { leftPaise: number; interestPaise: number; chargeKnown: boolean; chargePaise: number; gstPaise: number; totalPaise: number; savesPaise: number };
export type LoanDetail = {
  loan: Loan; firstDue: string; months: number; emiPaise: number; paidBefore: number; feePaise: number; closeCharge: number | null; remindDays: number; interestPaidPaise: number; interestPaise: number;
  table: Month[]; years: { from: number; interestPaise: number; principalPaise: number; leftPaise: number }[]; payments: { number: number; due: string; paidOn: string; amountPaise: number }[]; events: LoanEvent[]; close: Close | null;
};

export type LoanSum = {
  emiPaise: number; rate: number; months: number; interestPaise: number; totalPaise: number; lastPaise: number; endsOn: string;
  years: { year: number; paidPaise: number; interestPaise: number; leftPaise: number }[]; others: { months: number; emiPaise: number; interestPaise: number }[];
};
export type NoCost = { emiPaise: number; interestPaise: number; gstPaise: number; feePaise: number; feeGstPaise: number; lostPaise: number; totalPaise: number; realRate: number };
type Course = { emiPaise: number; savedPaise: number; fewer: number; endsOn: string | null; left: number[] };
export type Early = { chargePaise: number; from: string; leftPaise: number; now: Course; shorter: Course; smaller: Course | null };
type Plan = { months: number; freeOn: string; interestPaise: number; ends: { id: number; name: string; icon: string; on: string }[] };
export type Order = { loans: number; extraPaise: number; now: Plan; rate: Plan; smallest: Plan };
export type EmiCheck = {
  answer: 'FITS' | 'TIGHT' | 'TOO_MUCH' | 'UNKNOWN'; needsSalary: boolean; needsLimit: boolean; incomePaise: number; billsPaise: number; emisPaise: number; sipsPaise: number; savingPaise: number; spendingPaise: number;
  weeks: number | null; newEmiPaise: number; leftPaise: number; emiPercent: number; mostPaise: number; havePaise: number; saveMonths: number | null;
};

export const useLoans = () => useQuery({ queryKey: ['loans'], queryFn: () => api<Loans>('/loans') });
export const useLoan = (id: number) => useQuery({ queryKey: ['loans', id], queryFn: () => api<LoanDetail>(`/loans/${id}`), enabled: id > 0 });

/** What if: asked while he types, saved nowhere. ask is null while something is missing. */
export function useAsk<T>(path: string, ask: object | null) {
  const text = useLater(ask && JSON.stringify(ask));
  const answer = useQuery({ queryKey: ['ask', path, text], queryFn: () => api<T>(path, 'POST', JSON.parse(text!)), enabled: !!text, placeholderData: keepPreviousData, gcTime: 0 });
  // fresh: the answer is for what he sees in the boxes now. Before that, nothing may be saved with it.
  return { data: text && ask ? answer.data : undefined, error: text && ask ? answer.error : null, fresh: !!ask && text === JSON.stringify(ask) && answer.isSuccess && !answer.isPlaceholderData };
}
export function useAskFor<T>(path: string | null) {
  const later = useLater(path);
  const answer = useQuery({ queryKey: ['ask', later], queryFn: () => api<T>(later!), enabled: !!later, placeholderData: keepPreviousData, gcTime: 0 });
  return { data: later && path ? answer.data : undefined, error: later && path ? answer.error : null };
}

/** The value he stopped at, not every key on the way. */
function useLater<T>(value: T) {
  const [later, setLater] = useState(value);
  useEffect(() => { const timer = setTimeout(() => setLater(value), 250); return () => clearTimeout(timer); }, [value]);
  return later;
}

/** 7.5 for "7.5" or "7,5". null: not a number from 0 to most. */
export const percent = (text: string, most = 60) => { const t = text.replace(',', '.'); return /^\d{1,2}(\.\d{0,3})?$/.test(t) && Number(t) <= most ? Number(t) : null; };
/** 10.5 for 10.500, and 17.92 for 17.917 */
export const rate = (n: number) => `${Math.round(n * 100) / 100}%`;
export const months = (n: number) => {
  const y = Math.floor(n / 12), m = n % 12;
  return [y > 0 && `${y} ${y === 1 ? 'year' : 'years'}`, (m > 0 || y === 0) && `${m} ${m === 1 ? 'month' : 'months'}`].filter(Boolean).join(' ');
};

/** How many EMIs had their day before today, when the first one was on this day. */
export function paidSoFar(first: string, today: string): number {
  if (!first || first >= today) return 0;
  const [y1 = 0, m1 = 0, d1 = 0] = first.split('-').map(Number), [y2 = 0, m2 = 0, d2 = 0] = today.split('-').map(Number);
  const due = Math.min(d1, new Date(Date.UTC(y2, m2, 0)).getUTCDate()); // the 31st is the last day in a short month
  return (y2 - y1) * 12 + (m2 - m1) + (due < d2 ? 1 : 0);
}
