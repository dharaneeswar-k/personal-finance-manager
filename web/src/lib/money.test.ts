import { expect, test } from 'vitest';
import { listAmount, press, rupees, signed, toInput, toPaise, typedRupees } from './money';

test('Indian grouping, paise only when needed', () => {
  expect(rupees(10000000)).toBe('₹1,00,000');
  expect(rupees(123456700)).toBe('₹12,34,567');
  expect(rupees(125050)).toBe('₹1,250.50');
  expect(rupees(5)).toBe('₹0.05');
  expect(rupees(0)).toBe('₹0');
  expect(rupees(-40000)).toBe('−₹400');
});

test('signs', () => {
  expect(signed(35000)).toBe('+₹350');
  expect(signed(-15000)).toBe('−₹150');
  expect(signed(0)).toBe('₹0');
  expect(listAmount(-1500)).toBe('₹15');
  expect(listAmount(4000)).toBe('+₹40');
});

test('typed text becomes exact paise', () => {
  expect(toPaise('1,250.5')).toBe(125050);
  expect(toPaise('₹1,00,000')).toBe(10000000);
  expect(toPaise('0.29')).toBe(29);
  expect(toPaise('-500')).toBe(-50000);
  expect(toPaise('')).toBeNull();
  expect(toPaise('12.345')).toBeNull();
  expect(toPaise('abc')).toBeNull();
  for (const p of [1, 29, 1500, 125050, -500]) expect(toPaise(toInput(p))).toBe(p);
});

test('number pad', () => {
  const type = (keys: string[]) => keys.reduce(press, '');
  expect(type(['0', '1', '5'])).toBe('15');
  expect(type(['.', '5', '0', '9'])).toBe('0.50');
  expect(type(['1', '2', 'back'])).toBe('1');
  expect(type([...'1234567890'])).toBe('123456789');
  expect(typedRupees('')).toBe('₹0');
  expect(typedRupees('100000.')).toBe('₹1,00,000.');
});
