import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { api } from './api';

export type Period = 'WEEK' | 'MONTH' | 'YEAR';
export type Bar = { from: string; to: string; incomePaise: number; spentPaise: number };
export type Slice = { id: number | null; name: string; icon: string; colour: string; amountPaise: number; percent: number; beforePaise: number };
export type NetWorth = { totalPaise: number; accountsPaise: number; investmentsPaise: number; owedToMePaise: number; iOwePaise: number; line: { date: string; amountPaise: number }[] };
export type Report = {
  period: Period; from: string; to: string; before: string; after: string | null; soFar: boolean;
  incomePaise: number; spentPaise: number; savedPaise: number; savedPercent: number | null; beforeIncomePaise: number; beforeSpentPaise: number;
  bars: Bar[]; categories: Slice[]; sources: Slice[]; shops: { name: string; amountPaise: number; times: number }[];
};

export type Forecast = { state: 'READY' | 'WAIT' | 'OFF'; monthEnd: string; weeksNeeded: number; lowPaise: number; usualPaise: number; highPaise: number };
export type Learning = { on: boolean; checked: number; needed: number; fullCategories: number; neededCategories: number; neededEach: number };
export const useForecast = (enabled: boolean) => useQuery({ queryKey: ['forecast'], enabled, queryFn: () => api<Forecast>('/insights/forecast') });
export const useLearning = () => useQuery({ queryKey: ['learning'], queryFn: () => api<Learning>('/insights/learning') });

export const useReport = (period: Period, date: string) =>
  useQuery({ queryKey: ['report', period, date], queryFn: () => api<Report>(`/reports?period=${period}${date ? `&date=${date}` : ''}`), placeholderData: keepPreviousData });
export const useNetWorth = () => useQuery({ queryKey: ['net-worth'], queryFn: () => api<NetWorth>('/net-worth') });
