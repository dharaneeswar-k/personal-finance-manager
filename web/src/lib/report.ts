import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { api } from './api';

export type Period = 'WEEK' | 'MONTH' | 'YEAR';
export type Bar = { from: string; to: string; incomePaise: number; spentPaise: number };
export type Slice = { id: number | null; name: string; icon: string; colour: string; amountPaise: number; percent: number; beforePaise: number };
export type Point = { date: string; amountPaise: number };
/** The two month amounts and the loans can be missing in the last data that an older version of the app kept on the phone. */
export type NetWorth = { totalPaise: number; accountsPaise: number; investmentsPaise: number; owedToMePaise: number; iOwePaise: number; loansPaise?: number; monthPaise?: number; monthGrowthPaise?: number; line: Point[] };
type Part = { names: string[]; amountPaise: number };
type Ready = {
  ready: true; from: string; until: string; nowPaise: number; income: Part; bills: Part; loans?: Part; costs: Part; spendingPaise: number; dailyLimitPaise: number; weeks: number | null;
  oneTime: { name: string; amountPaise: number }[]; interestPaise: number; pricedPaise: number; goalsPaise: number; savedPerMonthPaise: number; thenPaise: number; line: Point[];
};
export type YearAhead = Ready | { ready: false; needsSalary: boolean; needsLimit: boolean };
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
export const useYearAhead = () => useQuery({ queryKey: ['year-ahead'], queryFn: () => api<YearAhead>('/net-worth/year') });
