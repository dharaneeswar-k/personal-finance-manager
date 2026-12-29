import { expect, test } from 'vitest';
import { nextOpen, type SetupStep } from './setup';

const steps = (open: string): SetupStep[] => (['BALANCES', 'SALARY', 'BILLS', 'LIMIT'] as const).map((step, i) => ({ step, done: open[i] === 'd', skipped: open[i] === 's' }));

test('the next open step, and back to one before it', () => {
  expect(nextOpen(steps('oooo'))).toBe('BALANCES');
  expect(nextOpen(steps('oooo'), 'BALANCES')).toBe('SALARY');
  expect(nextOpen(steps('odso'), 'BALANCES')).toBe('LIMIT');
  expect(nextOpen(steps('odso'), 'LIMIT')).toBe('BALANCES');
  expect(nextOpen(steps('ddds'), 'LIMIT')).toBeNull();
  // Still open because he only looked at it: it does not send him back to itself.
  expect(nextOpen(steps('dddo'), 'LIMIT')).toBeNull();
});
