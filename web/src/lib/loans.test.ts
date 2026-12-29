import { expect, test } from 'vitest';
import { months, paidSoFar, percent, rate } from './loans';

test('counts the EMIs whose day is before today', () => {
  expect(paidSoFar('2026-09-12', '2027-01-10')).toBe(4);
  expect(paidSoFar('2026-09-12', '2027-01-12')).toBe(4); // today is not paid yet
  expect(paidSoFar('2026-09-12', '2027-01-13')).toBe(5);
  expect(paidSoFar('2027-02-05', '2027-01-10')).toBe(0);
  expect(paidSoFar('2027-01-10', '2027-01-10')).toBe(0);
  expect(paidSoFar('', '2027-01-10')).toBe(0);
  expect(paidSoFar('2026-12-31', '2027-02-28')).toBe(2); // the 31st is the 28th in February, today
  expect(paidSoFar('2026-12-31', '2027-03-01')).toBe(3);
});

test('reads and writes rates and months', () => {
  expect(percent('7,5')).toBe(7.5);
  expect(percent('61')).toBeNull();
  expect(percent('')).toBeNull();
  expect(rate(17.917)).toBe('17.92%');
  expect(rate(14)).toBe('14%');
  expect([months(1), months(12), months(15), months(240), months(0)]).toEqual(['1 month', '1 year', '1 year 3 months', '20 years', '0 months']);
});
