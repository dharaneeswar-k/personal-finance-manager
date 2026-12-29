import { useState } from 'react';
import { useSearchParams } from 'react-router';
import { Icon } from '../../components/Icon';
import { RowList } from '../../components/RowList';
import { Amt, BackHeader, Wait } from '../../components/ui';
import { useCoach, type Week } from '../../lib/coach';
import { dayMonth, dayShort, longDay, weekDay } from '../../lib/dates';
import { whole } from '../../lib/invest';
import { rupees } from '../../lib/money';
import { Changes } from './WhyPage';

/** One week, Monday to Sunday, next to the week before. */
export function WeekPage() {
  const [params, setParams] = useSearchParams();
  const ago = Math.max(0, Math.min(52, Number(params.get('ago')) || 0));
  const week = useCoach<Week>(`week?ago=${ago}`);
  const w = week.data;
  const go = (n: number) => setParams(n ? { ago: String(n) } : {}, { replace: true });
  return (
    <div className="screen">
      <BackHeader title="My week" />
      <div className="row period">
        <button type="button" className="glass round" aria-label="The week before" disabled={ago >= 52} onClick={() => go(ago + 1)}><Icon name="line-back" /></button>
        <span className="label">{ago === 0 ? 'This week' : ago === 1 ? 'Last week' : w ? `${dayShort(w.from)} to ${dayShort(w.to)}` : `${ago} weeks ago`}</span>
        <button type="button" className="glass round" aria-label="The week after" disabled={ago === 0} onClick={() => go(ago - 1)}><span className="flip"><Icon name="line-back" /></span></button>
      </div>
      {!w ? <Wait error={week.error} retry={() => week.refetch()} /> : <Show key={w.from} w={w} />}
    </div>
  );
}

function Show({ w }: { w: Week }) {
  const [on, setOn] = useState<string | null>(null);
  const big = rupees(w.spentPaise), most = Math.max(1, ...w.days.map((d) => d.spentPaise));
  const less = w.beforePaise === null ? null : whole(w.beforePaise - w.spentPaise);
  const chosen = w.days.find((d) => d.date === on);
  return (
    <>
      <section className="card">
        <h2 className="card-label">You spent, {dayMonth(w.from)} to {dayMonth(w.to)}</h2>
        <Amt block className={`big ${big.length > 8 ? 'long' : 'mid'}`}>{big}</Amt>
        <div className="card-line card-part"><span>{less === null ? 'Nothing to compare yet' : less === 0 ? 'The same as before' : <><Amt>{rupees(Math.abs(less))}</Amt> {less > 0 ? 'less' : 'more'} than {w.over ? 'the week before' : 'the same days last week'}</>}</span></div>
      </section>
      <section>
        <h2 className="title">Each day</h2>
        <div className="glass thing mt">
          <p className="soft" aria-live="polite">{chosen ? <>{longDay(chosen.date)}: <Amt className="strong dark">{rupees(chosen.spentPaise)}</Amt>{chosen.inLimit !== null && (chosen.inLimit ? ', in your limit' : ', over your limit')}</> : w.withLimit > 0 ? `${w.inLimit} of ${w.withLimit} days in your limit` : 'Tap a day to see it'}</p>
          <div className="bars">{w.days.map((d) => (
            <button key={d.date} type="button" aria-pressed={d.date === on} aria-label={`${longDay(d.date)}`} onClick={() => setOn(d.date === on ? null : d.date)}>
              <span className="pair"><span className="k-out" style={{ height: `${(d.spentPaise / most) * 100}%` }} /></span><span className="bar-name">{weekDay(d.date)}</span>
            </button>
          ))}</div>
        </div>
      </section>
      {w.biggest.length > 0 && <section>
        <h2 className="title">Largest payments</h2>
        <RowList rows={w.biggest.map((b) => ({ to: `/entry/${b.id}`, icon: b.icon, name: b.name, text: longDay(b.date), paise: b.amountPaise }))} />
      </section>}
      {w.changes.length > 0 && <section><h2 className="title">What changed</h2><Changes changes={w.changes} /></section>}
      <div className="glass list">
        <div><span className="soft">Bills and EMIs</span><Amt className="list-amount">{rupees(w.billsPaise)}</Amt></div>
        <div><span className="soft">Came in</span><Amt className="list-amount in">{rupees(w.inPaise)}</Amt></div>
      </div>
    </>
  );
}
