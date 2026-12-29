import { useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { Amt } from '../../components/ui';
import { api } from '../../lib/api';
import { monthName } from '../../lib/dates';
import { whole } from '../../lib/invest';
import { rupees } from '../../lib/money';

/** Percent times ten. */
type Past = { months: number; from: string | null; growth: { years: number; perYear: number }[]; rolling: { worst: number; middle: number; best: number; howMany: number; below: number } | null; sipPaise: number; sip: { low: number; middle: number; high: number } | null; all: boolean };
const percent = (tenths: number) => `${tenths > 0 ? '+' : tenths < 0 ? '−' : ''}${(Math.abs(tenths) / 10).toFixed(1)}%`;
const years = (n: number) => (n === 1 ? '1 year' : `${n} years`);

/** What this fund really did, from AMFI's month-end prices. The past, never a promise, and no word about buying or selling. */
export function FundPast({ id }: { id: number }) {
  const past = useQuery({ queryKey: ['investments', id, 'past'], queryFn: () => api<Past>(`/investments/${id}/past`) });
  const [open, setOpen] = useState(false);
  const p = past.data;
  if (!p?.growth.length) return p && !p.all ? <p className="soft">I am collecting the old prices of this fund, a few months each time. Then you see here how it did.</p> : null;
  return (
    <section>
      <h2 className="title">What it did before</h2>
      <div className="glass list mt">
        {p.growth.map((g) => <div key={g.years}><span className="soft">{years(g.years)}{g.years > 1 && ', each year'}</span><span className={`label${g.perYear < 0 ? ' loss' : ''}`}>{percent(g.perYear)}</span></div>)}
        {p.rolling && <button type="button" aria-expanded={open} onClick={() => setOpen(!open)}><span className="link-text">{open ? 'Show less' : 'Good and bad years'}</span></button>}
        {open && p.rolling && <>
          <div><span className="soft">Worst 12 months</span><span className={`label${p.rolling.worst < 0 ? ' loss' : ''}`}>{percent(p.rolling.worst)}</span></div>
          <div><span className="soft">Middle</span><span className="label">{percent(p.rolling.middle)}</span></div>
          <div><span className="soft">Best 12 months</span><span className="label">{percent(p.rolling.best)}</span></div>
          <div><span className="soft">Lost money in</span><span className="label">{p.rolling.below} of {p.rolling.howMany}</span></div>
        </>}
      </div>
      {open && p.sip && <p className="note"><Amt>{rupees(p.sipPaise)}</Amt> a month for 5 years, with times like these in another order: <Amt>{rupees(whole(p.sip.low))}</Amt> to <Amt>{rupees(whole(p.sip.high))}</Amt>, in the middle <Amt>{rupees(whole(p.sip.middle))}</Amt>. You put in <Amt>{rupees(p.sipPaise * 60)}</Amt>.</p>}
      <p className="note">Month-end prices from AMFI, since {monthName(p.from!)}{p.all ? '' : ', and more is coming'}. It can go differently from now on.</p>
    </section>
  );
}
