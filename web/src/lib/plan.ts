import { useQuery } from '@tanstack/react-query';
import { api, type Txn } from './api';

export type Budget = {
  categoryId: number; category: string; icon: string; colour: string; hasLimit: boolean;
  limitPaise: number; spentPaise: number; leftPaise: number; barPercent: number;
};
export type Repeat = 'ONCE' | 'WEEKLY' | 'MONTHLY' | 'QUARTERLY' | 'YEARLY';
export const REPEATS: { id: Repeat; name: string }[] = [
  { id: 'MONTHLY', name: 'Every month' }, { id: 'WEEKLY', name: 'Every week' }, { id: 'QUARTERLY', name: 'Every 3 months' },
  { id: 'YEARLY', name: 'Every year' }, { id: 'ONCE', name: 'Only once' },
];
export type Bill = {
  id: number; name: string; amountPaise: number; moneyIn: boolean; categoryId: number; category: string; icon: string; accountId: number;
  repeats: Repeat; nextDue: string; inDays: number; remindDays: number; canUndo: boolean; maybePaid: Txn | null;
};
export type Goal = {
  id: number; name: string; emergency: boolean; targetPaise: number; targetDate: string; savedPaise: number; perMonthPaise: number; barPercent: number;
  entries: { id: number; amountPaise: number; date: string }[];
};
export type Year = { totalPaise: number; perMonthPaise: number; costs: { id: number; name: string; amountPaise: number; dueOn: string; setAsidePaise?: number; perMonthPaise: number; done: boolean }[] };
export type Person = { id: number; name: string; openingPaise: number; balancePaise: number; entries: Txn[] };
export type People = { owedToMePaise: number; iOwePaise: number; people: Person[] };
export type Notice = { id: number; title: string; body: string; link: string; at: string; unread: boolean };

export type Afford = { freePaise: number; havePaise: number; billsPaise: number; emisPaise?: number; cardsPaise: number; sipsPaise?: number; goalsPaise: number; undiyalPaise: number; dailyPaise: number; dailyLimitPaise: number; until: string; salaryKnown: boolean };

export const useAfford = () => useQuery({ queryKey: ['afford'], queryFn: () => api<Afford>('/afford') });
export const useBudgets = () => useQuery({ queryKey: ['budgets'], queryFn: () => api<Budget[]>('/budgets') });
export const useBills = () => useQuery({ queryKey: ['bills'], queryFn: () => api<Bill[]>('/bills') });
export const useGoals = () => useQuery({ queryKey: ['goals'], queryFn: () => api<Goal[]>('/goals') });
export const useYear = () => useQuery({ queryKey: ['year'], queryFn: () => api<Year>('/year') });
export const usePeople = () => useQuery({ queryKey: ['people'], queryFn: () => api<People>('/people') });

/** today, tomorrow, in 9 days, 2 days late */
export const inDays = (n: number) => (n === 0 ? 'today' : n === 1 ? 'tomorrow' : n > 0 ? `in ${n} days` : n === -1 ? '1 day late' : `${-n} days late`);
