import { useQuery } from '@tanstack/react-query';
import { api } from './api';

export type CardBill = { statementDate: string; dueDate: string; inDays: number; openPaise: number };
export type CardDetails = {
  limitPaise: number; leftPaise: number; statementDay: number; dueDay: number; remindDays: number;
  bill: CardBill; billPaid: boolean; next: CardBill; fd: { id: number; name: string; valuePaise: number; maturityDate: string; inDays: number } | null; fdGone: boolean;
};
/** owedPaise is minus when he paid too much. details is null until the limit and dates are added. */
export type Card = { id: number; name: string; owedPaise: number; details: CardDetails | null };

export const useCards = () => useQuery({ queryKey: ['cards'], queryFn: () => api<Card[]>('/cards') });
