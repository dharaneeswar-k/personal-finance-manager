import { expect, test } from 'vitest';
import { addDays, dayName, indiaToday, longDay, untilIndiaMidnight } from './dates';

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
