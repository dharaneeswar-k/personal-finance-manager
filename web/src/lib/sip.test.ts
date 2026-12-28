import { expect, test } from 'vitest';
import { costLater, inTodaysMoney, monthlyFor, onceFor, onceYears, sipYears } from './sip';

const end = (monthly: number, years: number, rate: number, raise = 0) => sipYears({ monthlyPaise: monthly * 100, years, rate, raise }).at(-1)!;

test('a SIP by hand: two payments a month apart, and the known formula for 10 years', () => {
  // ₹5,000 for 10 years at 12%: 5000 x ((1.01^120 - 1) / 0.01) x 1.01
  const formula = 5000 * ((Math.pow(1.01, 120) - 1) / 0.01) * 1.01;
  expect(end(5000, 10, 12)).toEqual({ year: 10, monthlyPaise: 500000, putInPaise: 60000000, worthPaise: Math.round(formula * 100) });
  expect(Math.round(end(5000, 10, 12).worthPaise / 100)).toBe(1161695);
  expect(end(1000, 1, 0).worthPaise).toBe(1200000);
});

test('raising it each year goes to whole rupees and puts in more', () => {
  const rows = sipYears({ monthlyPaise: 100100, years: 3, rate: 0, raise: 5 });
  expect(rows.map((r) => r.monthlyPaise)).toEqual([100100, 105100, 110400]);
  expect(rows.map((r) => r.putInPaise)).toEqual([1201200, 2462400, 3787200]);
  expect(rows.at(-1)!.worthPaise).toBe(3787200);
  // One year at a time by hand: the first year's money grows on for 12 more months
  const year = (monthly: number) => { let w = 0; for (let m = 0; m < 12; m++) w = (w + monthly) * 1.01; return w; };
  expect(end(1000, 2, 12, 10).worthPaise).toBe(Math.round(year(100000) * Math.pow(1.01, 12) + year(110000)));
});

test('one payment grows once a year', () => {
  const rows = onceYears(10000000, 10, 12);
  expect(rows[0]!.worthPaise).toBe(11200000);
  expect(Math.round(rows[9]!.worthPaise / 100)).toBe(310585);
  expect(rows[9]!.putInPaise).toBe(10000000);
});

test('the amount for a goal is the smallest one that reaches it', () => {
  for (const [goal, years, rate, raise] of [[1000000, 10, 12, 0], [250000, 3, 7.5, 0], [5000000, 20, 12, 10], [100, 40, 30, 50], [99999999, 1, 0, 0]] as const) {
    const monthly = monthlyFor(goal * 100, { years, rate, raise });
    expect(end(monthly / 100, years, rate, raise).worthPaise).toBeGreaterThanOrEqual(goal * 100);
    if (monthly > 100) expect(end(monthly / 100 - 1, years, rate, raise).worthPaise).toBeLessThan(goal * 100);
  }
  expect(monthlyFor(100000000, { years: 10, rate: 12, raise: 0 })).toBe(430500);
  const once = onceFor(100000000, 10, 12);
  expect(onceYears(once, 10, 12)[9]!.worthPaise).toBeGreaterThanOrEqual(100000000);
  expect(onceYears(once - 100, 10, 12)[9]!.worthPaise).toBeLessThan(100000000);
});

test('prices go up', () => {
  expect(costLater(100000000, 10, 6)).toBe(179084770);
  expect(inTodaysMoney(179084770, 10, 6)).toBe(100000000);
});

test('the largest numbers he can type stay exact', () => {
  expect(Number.isSafeInteger(end(99999999, 40, 30, 0).putInPaise)).toBe(true);
});
