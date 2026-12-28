import { useQuery } from '@tanstack/react-query';
import { api } from './api';
import { dayShort } from './dates';
import { inDays } from './plan';

/** id: the bill, the card or the fund. soFar: a card bill that is not made yet. date: a weekly bill is there once for each week. */
export type Due = { kind: 'BILL' | 'CARD' | 'SIP'; id: number; name: string; icon: string; amountPaise: number; date: string; inDays: number; soFar: boolean };
export type Dues = { totalPaise: number; havePaise: number; shortPaise: number; items: Due[] };

export const useDues = () => useQuery({ queryKey: ['dues'], queryFn: () => api<Dues>('/dues') });

/** Opens at the place where one more tap marks it as paid. */
export const payLink = (d: Due) => (d.kind === 'SIP' ? `/investments/${d.id}` : d.kind === 'CARD' ? `/plan/cards/${d.id}${d.soFar ? '' : '#pay'}` : `/plan/bills?open=${d.id}`);
export const dueText = (d: Due) => (d.kind === 'SIP' ? `SIP, ${inDays(d.inDays)}` : d.soFar ? `So far, due ${dayShort(d.date)}` : d.inDays < 0 ? inDays(d.inDays) : `Due ${inDays(d.inDays)}`);
/** The same, with the day itself. */
export const dueDay = (d: Due) => (d.soFar ? dueText(d) : `${d.kind === 'SIP' ? 'SIP, ' : ''}${dayShort(d.date)}, ${inDays(d.inDays)}`);
