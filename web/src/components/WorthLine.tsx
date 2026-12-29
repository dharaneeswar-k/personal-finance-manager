import { useState, type KeyboardEvent, type PointerEvent, type ReactNode } from 'react';
import { dayShort, daysBetween, shortDay } from '../lib/dates';
import { whole } from '../lib/invest';
import { rupees } from '../lib/money';
import type { Point } from '../lib/report';
import { Amt, useHide } from './ui';

/** One amount over time. Slide over it, or use the arrow keys: the date and amount above it follow. ahead: not real yet, so the line is dashed. under: a second amount for each point, such as what he put in. text: how to write an amount. end: the name of the last day, when it is not today. start: the point it shows first, when it is not the last one. */
export function WorthLine({ line, label, day, ahead, under = [], start, text = (paise) => rupees(whole(paise)), end = 'Today', children }: { line: Point[]; label: string; day: (date: string, at: number) => string; ahead?: boolean; under?: number[]; start?: number; text?: (paise: number) => string; end?: string; children?: ReactNode | ((at: number) => ReactNode) }) {
  const { hidden } = useHide();
  const [chosen, setChosen] = useState<number | null>(start ?? null);
  const last = line.length - 1, on = Math.min(chosen ?? last, last), p = line[on]!;
  const all = [...line.map((q) => q.amountPaise), ...under], low = Math.min(...all), high = Math.max(...all);
  const x = (i: number) => 8 + (i / last) * 284;
  const y = (paise: number) => (high === low ? 50 : 88 - ((paise - low) / (high - low)) * 76);
  const amount = `${ahead && on > 0 ? 'About ' : ''}${text(p.amountPaise)}`, gap = daysBetween(line.at(-2)!.date, line.at(-1)!.date);
  const pick = (e: PointerEvent<SVGSVGElement>) => {
    const box = e.currentTarget.getBoundingClientRect();
    const at = (((e.clientX - box.left) / box.width) * 300 - 8) / 284; // the line starts 8 inside the picture
    setChosen(Math.max(0, Math.min(last, Math.round(at * last))));
  };
  const key = (e: KeyboardEvent) => {
    const to = { ArrowLeft: on - 1, ArrowDown: on - 1, ArrowRight: on + 1, ArrowUp: on + 1, Home: 0, End: last }[e.key];
    if (to === undefined) return;
    e.preventDefault();
    setChosen(Math.max(0, Math.min(last, to)));
  };
  return <>
    <p className="soft">{day(p.date, on)}</p>
    <Amt block className="worth">{amount}</Amt>
    {typeof children === 'function' ? children(on) : children}
    <svg viewBox="0 0 300 100" className="worth-line" role="slider" tabIndex={0} aria-label={label} aria-valuemin={0} aria-valuemax={last} aria-valuenow={on}
      aria-valuetext={hidden ? shortDay(p.date) : `${shortDay(p.date)}, ${amount}`} onPointerDown={pick} onPointerMove={pick} onKeyDown={key}>
      {low < 0 && high > 0 && <line x1="8" x2="292" y1={y(0)} y2={y(0)} stroke="rgba(27,24,66,.2)" />}
      {under.length > 0 && <polyline points={under.map((paise, i) => `${x(i)},${y(paise)}`).join(' ')} fill="none" stroke="#178A54" strokeWidth="2" strokeLinejoin="round" strokeLinecap="round" />}
      <polyline points={line.map((q, i) => `${x(i)},${y(q.amountPaise)}`).join(' ')} fill="none" stroke="#6A44D6" strokeWidth="2" strokeLinejoin="round" strokeLinecap="round" strokeDasharray={ahead ? '1 5' : undefined} />
      <circle cx={x(on)} cy={y(p.amountPaise)} r="5" fill="#6A44D6" stroke="#fff" strokeWidth="2" />
    </svg>
    <div className="between line-ends"><span>{ahead ? 'Today' : dayShort(line[0]!.date)}</span><span>Slide to see each {gap < 7 ? 'day' : gap === 7 ? 'week' : gap < 32 ? 'month' : 'year'}</span><span>{ahead ? shortDay(line[last]!.date) : end}</span></div>
  </>;
}
