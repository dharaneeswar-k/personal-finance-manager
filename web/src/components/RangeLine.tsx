import { useState, type KeyboardEvent, type PointerEvent, type ReactNode } from 'react';
import type { Point } from '../lib/coach';
import { longDay, shortDay } from '../lib/dates';
import { whole } from '../lib/invest';
import { rupees } from '../lib/money';
import { Amt, useHide } from './ui';

const about = (paise: number) => rupees(whole(paise));

/** What he will have on each day: a line, and around it the range that 8 of 10 runs stay in. Slide over it: the day and the amounts above it follow. */
export function RangeLine({ line, label, note }: { line: Point[]; label: string; /** what happens on that day */ note: (date: string) => ReactNode }) {
  const { hidden } = useHide();
  const last = line.length - 1;
  const [chosen, setChosen] = useState(last);
  const on = Math.min(chosen, last), p = line[on]!;
  const low = Math.min(0, ...line.map((q) => q.lowPaise)), high = Math.max(1, ...line.map((q) => q.highPaise));
  const x = (i: number) => (last ? 8 + (i / last) * 284 : 150);
  const y = (paise: number) => 112 - ((paise - low) / (high - low)) * 100;
  const pick = (e: PointerEvent<SVGSVGElement>) => {
    const box = e.currentTarget.getBoundingClientRect();
    setChosen(Math.max(0, Math.min(last, Math.round(((((e.clientX - box.left) / box.width) * 300 - 8) / 284) * last))));
  };
  const key = (e: KeyboardEvent) => {
    const to = { ArrowLeft: on - 1, ArrowDown: on - 1, ArrowRight: on + 1, ArrowUp: on + 1, Home: 0, End: last }[e.key];
    if (to === undefined) return;
    e.preventDefault();
    setChosen(Math.max(0, Math.min(last, to)));
  };
  const flat = p.lowPaise === p.highPaise;
  const range = flat ? about(p.middlePaise) : `${about(p.lowPaise)} to ${about(p.highPaise)}`;
  return (
    <>
      <p className="soft">{longDay(p.date)}</p>
      <Amt block className="worth">About {about(p.middlePaise)}</Amt>
      <p className="soft range-text">{flat ? 'At the end of the day' : <>Most likely <Amt>{range}</Amt></>}</p>
      <p className="soft range-text">{note(p.date)}</p>
      <svg viewBox="0 0 300 120" className="worth-line" role="slider" tabIndex={0} aria-label={label} aria-valuemin={0} aria-valuemax={last} aria-valuenow={on}
        aria-valuetext={hidden ? shortDay(p.date) : `${shortDay(p.date)}, about ${about(p.middlePaise)}, ${range}`} onPointerDown={pick} onPointerMove={pick} onKeyDown={key}>
        <line x1="8" x2="292" y1={y(0)} y2={y(0)} stroke="rgba(27,24,66,.25)" />
        <polygon points={[...line.map((q, i) => `${x(i)},${y(q.highPaise)}`), ...line.map((q, i) => `${x(i)},${y(q.lowPaise)}`).reverse()].join(' ')} fill="#6A44D6" opacity=".18" />
        <polyline points={line.map((q, i) => `${x(i)},${y(q.middlePaise)}`).join(' ')} fill="none" stroke="#6A44D6" strokeWidth="2" strokeLinejoin="round" strokeLinecap="round" />
        <line x1={x(on)} x2={x(on)} y1="8" y2="112" stroke="rgba(27,24,66,.3)" strokeDasharray="2 3" />
        <circle cx={x(on)} cy={y(p.middlePaise)} r="5" fill="#6A44D6" stroke="#fff" strokeWidth="2" />
      </svg>
      <div className="between line-ends"><span>Today</span><span>Slide to see each day</span><span>{shortDay(line[last]!.date)}</span></div>
    </>
  );
}
