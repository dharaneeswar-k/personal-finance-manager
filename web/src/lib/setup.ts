import { useQuery } from '@tanstack/react-query';
import { api } from './api';

export type StepName = 'BALANCES' | 'SALARY' | 'BILLS' | 'LIMIT' | 'FACE' | 'NOTIFY' | 'SMS' | 'BACKUP';
export type SetupStep = { step: StepName; done: boolean; skipped: boolean };

export const useSetup = () => useQuery({ queryKey: ['setup'], queryFn: () => api<SetupStep[]>('/setup') });

/** The next one that is still open after this one, or the first open one before it. */
export function nextOpen(steps: SetupStep[], after?: StepName): StepName | null {
  const at = steps.findIndex((s) => s.step === after);
  return [...steps.slice(at + 1), ...steps.slice(0, Math.max(0, at))].find((s) => !s.done && !s.skipped)?.step ?? null;
}
