import { expect, test } from 'vitest';
import { addDays, dayName, indiaToday, longDay, nextOnDay, untilIndiaMidnight } from './dates';

test('day names', () => {
  expect(longDay('2026-12-27')).toBe('Sunday, 27 December');
  expect(dayName('2027-01-01', '2027-01-01')).toBe('Today');
  expect(dayName('2026-12-31', '2027-01-01')).toBe('Yesterday');
  expect(dayName('2026-12-30', '2027-01-01')).toBe('30 December 2026');
  expect(addDays('2027-03-01', -1)).toBe('2027-02-28');
});

test('today is the day in India', () => {
  expect(indiaToday(Date.parse('2027-01-01T18:29:59Z'))).toBe('2027-01-01');
  expect(indiaToday(Date.parse('2027-01-01T18:30:00Z'))).toBe('2027-01-02');
  expect(untilIndiaMidnight(Date.parse('2027-01-01T18:29:59Z'))).toBe(1000);
});

test('the next time a day of the month comes', () => {
  expect(nextOnDay(5, '2026-12-29')).toBe('2027-01-05');
  expect(nextOnDay(29, '2026-12-29')).toBe('2026-12-29');
  expect(nextOnDay(31, '2027-02-01')).toBe('2027-02-28');
  // A SIP due on 5 February because January is done: the 12th is in February too, not two days from now.
  expect(nextOnDay(12, '2027-02-05', '2027-01-10')).toBe('2027-02-12');
  // It should have come on 5 January, today is the 10th: the 7th is over, so February.
  expect(nextOnDay(7, '2027-01-05', '2027-01-10')).toBe('2027-02-07');
});
