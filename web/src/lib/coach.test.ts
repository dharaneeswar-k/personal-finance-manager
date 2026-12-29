import { expect, test } from 'vitest';
import { amounts, chance } from './coach';

test('finds every amount in a text, so it can be hidden', () => {
  expect(amounts('Yes, about ₹1,02,000.50 is left')).toEqual(['Yes, about ', '₹1,02,000.50', ' is left']);
  expect(amounts('₹0 now, −₹40 later.')).toEqual(['', '₹0', ' now, ', '−₹40', ' later.']);
  expect(amounts('4 of 6 are good')).toEqual(['4 of 6 are good']);
});

test('never promises everything', () => {
  expect([100, 97, 0].map(chance)).toEqual(['more than 99 in 100', '97 in 100', 'less than 1 in 100']);
});
