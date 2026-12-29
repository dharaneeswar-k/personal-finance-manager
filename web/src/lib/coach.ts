import { useQuery } from '@tanstack/react-query';
import { api } from './api';

export type Line = { name: string; paise: number | null; text: string | null };
export type Go = { label: string; to: string };
export type Point = { date: string; lowPaise: number; middlePaise: number; highPaise: number };
export type Sure = { kind: string; id: number; name: string; icon: string; amountPaise: number; date: string; chance: number | null };
/** from: his own days, his daily limit, or nothing yet. */
export type Month = {
  from: 'DAYS' | 'LIMIT' | 'NOTHING'; until: string; days: number; toSalary: boolean; havePaise: number; undiyalPaise: number; comes: Sure[]; goes: Sure[]; spends: Point | null; ends: Point | null; safe: number | null; emptyOn: string | null;
  aDayPaise: number; limitPaise: number; limitEndPaise: number | null; usualADayPaise: number; line: Point[]; weeks: number; weeksNeeded: number; right: number; checks: number; offPercent: number;
};
export type Tip = { key: string; icon: string; title: string; text: string; sum: Line[]; act: { type: 'OPEN' | 'LIMIT' | 'CHALLENGE'; label: string; to: string | null; paise: number | null; categoryId: number | null }; danger: boolean };
export type State = 'GOOD' | 'LOOK' | 'UNKNOWN';
export type Check = { id: string; name: string; state: State; value: string; goal: string; sum: Line[]; next: Go | null };
export type Health = { good: number; known: number; checks: Check[] };
export type Habit = { id: string; icon: string; title: string; text: string; sum: Line[]; next: Go | null };
export type Learned = { weeks: number; habits: Habit[]; repeats: { shop: string; icon: string; every: 'WEEK' | 'MONTH' | 'YEAR'; amountPaise: number; beforePaise: number | null; next: string; known: boolean }[]; repeatsPerMonthPaise: number; later: { text: string; weeks: number }[] };
export type Challenge = { id: number; kind: 'LESS' | 'QUIET' | 'WITHOUT'; icon: string; title: string; text: string; state: 'RUNNING' | 'WON' | 'LOST'; target: number; done: number; starts: string; ends: string; daysLeft: number };
export type Idea = { kind: Challenge['kind']; categoryId: number | null; shop: string | null; target: number; icon: string; title: string; text: string };
export type Challenges = { now: Challenge | null; ideas: Idea[]; past: Challenge[]; won: number };
export type Page = { month: Month; tips: Tip[]; moreTips: number; health: Health; weeks: number; habits: Habit[]; week: { spentPaise: number; beforePaise: number | null }; challenge: Challenge | null; won: number };
export type Guess = { from: string; to: string; lowPaise: number; middlePaise: number; highPaise: number; realPaise: number; right: boolean };
export type Change = { categoryId: number | null; name: string; icon: string; beforePaise: number; nowPaise: number; timesBefore: number; timesNow: number; oftenPaise: number; pricePaise: number; shops: { name: string; beforePaise: number; nowPaise: number; timesBefore: number; timesNow: number }[] };
export type Why = { days: number; from: string | null; to: string | null; beforePaise: number; nowPaise: number; changes: Change[] };
export type Save = { weeks: number; items: { categoryId: number; name: string; icon: string; weeks: { usual: number; better: number; perMonth: number; of: number }; shop: string | null }[]; perMonthPaise: number };
export type Week = {
  from: string; to: string; over: boolean; spentPaise: number; beforePaise: number | null; billsPaise: number; inPaise: number; days: { date: string; spentPaise: number; inLimit: boolean | null }[]; inLimit: number; withLimit: number;
  biggest: { id: number; name: string; icon: string; amountPaise: number; date: string }[]; changes: Change[];
};
export type YearWith = { steps: { date: string; amountPaise: number }[]; endPaise: number; lowest: { date: string; amountPaise: number }; emptyOn: string | null; safe: number | null };
/** Null: no daily limit and too few entries, so there is nothing to count with. */
export type WhatIf = { now: YearWith | null; then: YearWith | null; perDayPaise: number; weeks: number | null; incomePaise: number; billsPaise: number };
export type GoalPaces = { goals: { id: number; name: string; targetPaise: number; savedPaise: number; wanted: string; perMonthPaise: number; needsPaise: number; on: string | null; late: boolean }[]; leftOverPaise: number | null };
export type Answer = { topic: string | null; title: string; text: string; sum: Line[]; links: Go[]; others: { topic: string; question: string }[] };
export type PriceRise = { year: number; percent: number };

export const useCoach = <T>(path = '') => useQuery({ queryKey: ['coach', path], queryFn: () => api<T>(`/coach${path && `/${path}`}`) });
export const startChallenge = (i: { kind: Challenge['kind']; categoryId?: number | null; shop?: string | null; target: number }) => api('/coach/challenges', 'POST', { kind: i.kind, categoryId: i.categoryId, shop: i.shop, target: i.target });
export const answerTip = (key: string, answer: 'USED' | 'LATER' | 'WRONG') => api('/coach/tips/answer', 'POST', { key, answer });
export const undoTip = (key: string) => api('/coach/tips/undo', 'POST', { key });

/** 97 is "97 in 100". Never all of 100: the next weeks can always be different. */
export const chance = (of100: number) => (of100 >= 99 ? 'more than 99 in 100' : of100 <= 1 ? 'less than 1 in 100' : `${of100} in 100`);
/** 1 is "Once" at the start of a line. */
export const Times = (n: number) => (n === 1 ? 'Once' : `${n} times`);
export const times = (n: number) => (n === 1 ? 'once' : `${n} times`);
/** The parts of a text that are amounts, so they can be hidden: ["You need ", "₹8,000", " on the 20th"]. */
export const amounts = (text: string) => text.split(/([−+]?₹[\d,]*\d(?:\.\d+)?)/);
