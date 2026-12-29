import { expect, test } from 'vitest';
import { daily, ofSalary, shares } from './payday';

test('the same sum as on the server', () => {
  const plan = { salaryPaise: 32_000_00, gonePaise: 0, mustPaise: 16_355_00, sipsPaise: 2_000_00, days: 30 };
  expect(daily(plan, 4_000_00)).toEqual({ pool: 9_645_00, aDay: 321_00, tooMuch: 0 });
  expect(daily(plan, 14_000_00)).toEqual({ pool: 0, aDay: 0, tooMuch: 355_00 });
  expect(ofSalary(32_345_00, 10)).toBe(3_234_00);
});

test('percents add up to 100', () => {
  expect(shares([16_355, 4_000, 2_000, 9_645])).toEqual([51, 13, 6, 30]);
  expect(shares([1, 1, 1])).toEqual([34, 33, 33]);
  expect(shares([0, 0])).toEqual([0, 0]);
  expect(shares([5, 0]).reduce((s, x) => s + x)).toBe(100);
});
