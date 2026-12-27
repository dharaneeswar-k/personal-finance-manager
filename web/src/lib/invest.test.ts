import { expect, test } from 'vitest';
import { fdMaturity, maturityDate } from './invest';

test('the FD sums from the docs', () => {
  expect(fdMaturity(5000000, 7, 12)).toBe(5359295);
  expect(fdMaturity(10000000, 6.5, 18)).toBe(11015478);
  expect(fdMaturity(2500000, 7.25, 24)).toBe(2886349);
});

test('a start on the 31st ends on the last day of a short month', () => {
  expect(maturityDate('2026-06-27', 12)).toBe('2027-06-27');
  expect(maturityDate('2026-12-31', 2)).toBe('2027-02-28');
  expect(maturityDate('2027-08-31', 6)).toBe('2028-02-29');
});
