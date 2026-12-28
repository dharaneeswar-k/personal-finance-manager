import { useState } from 'react';
import { shortDay } from '../lib/dates';
import { whole } from '../lib/invest';
import { rupees } from '../lib/money';
import type { NetWorth } from '../lib/report';
import { Amt } from './ui';

/** One point a month. Slide over it to see each one. */
export function WorthLine({ line }: { line: NetWorth['line'] }) {
  const [on, setOn] = useState(line.length - 1);
  const low = Math.min(...line.map((p) => p.amountPaise)), high = Math.max(...line.map((p) => p.amountPaise));
  const x = (i: number) => 8 + (i / (line.length - 1)) * 284;
  const y = (paise: number) => (high === low ? 50 : 88 - ((paise - low) / (high - low)) * 76);
  const p = line[on]!;
  return <>
    <svg viewBox="0 0 300 100" className="worth-line" role="img" aria-label={`From ${shortDay(line[0]!.date)} to ${shortDay(line.at(-1)!.date)}`}
      onPointerDown={(e) => pick(e)} onPointerMove={(e) => pick(e)}>
      <polyline points={line.map((q, i) => `${x(i)},${y(q.amountPaise)}`).join(' ')} fill="none" stroke="#6A44D6" strokeWidth="2" strokeLinejoin="round" strokeLinecap="round" />
      <circle cx={x(on)} cy={y(p.amountPaise)} r="5" fill="#6A44D6" stroke="#fff" strokeWidth="2" />
    </svg>
    <div className="between soft" aria-live="polite"><span>{shortDay(p.date)}</span><Amt className="strong dark">{rupees(whole(p.amountPaise))}</Amt></div>
  </>;

  function pick(e: React.PointerEvent<SVGSVGElement>) {
    const box = e.currentTarget.getBoundingClientRect();
    setOn(Math.max(0, Math.min(line.length - 1, Math.round(((e.clientX - box.left) / box.width) * (line.length - 1)))));
  }
}
