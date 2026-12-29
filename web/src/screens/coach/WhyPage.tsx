import { Link } from 'react-router';
import { Amt, BackHeader, Wait } from '../../components/ui';
import { times, Times, useCoach, type Change, type Why } from '../../lib/coach';
import { dayMonth } from '../../lib/dates';
import { whole } from '../../lib/invest';
import { rupees, signed } from '../../lib/money';
import { Fold } from './pieces';

/** What changed: each category, before and now, and whether he paid more often or more each time. */
export function WhyPage() {
  const why = useCoach<Why>('why');
  const w = why.data;
  if (!w) return <div className="screen"><BackHeader title="Why more, why less" /><Wait error={why.error} retry={() => why.refetch()} /></div>;
  if (!w.days) return <div className="screen"><BackHeader title="Why more, why less" /><div className="glass empty"><div className="label">I cannot compare yet</div><p className="soft">I need 2 weeks of entries. Then I put your last days next to the days before.</p></div></div>;
  const change = whole(w.nowPaise - w.beforePaise), big = rupees(Math.abs(change));
  return (
    <div className="screen">
      <BackHeader title="Why more, why less" />
      <section className="card">
        <h2 className="card-label">{change === 0 ? 'You spent the same' : `You spent ${change > 0 ? 'more' : 'less'}`}</h2>
        <Amt block className={`big ${big.length > 8 ? 'long' : 'mid'}`}>{big}</Amt>
        <div className="card-line card-part"><span>Before <Amt>{rupees(whole(w.beforePaise))}</Amt></span><span>Now <Amt>{rupees(whole(w.nowPaise))}</Amt></span></div>
      </section>
      {w.changes.length > 0 && <section>
        <h2 className="title">What changed</h2>
        <Changes changes={w.changes} />
      </section>}
      <p className="note">Now: {dayMonth(w.from!)} to {dayMonth(w.to!)}. Before: the {w.days} days before that. Bills and EMIs are not in this.</p>
    </div>
  );
}

export function Changes({ changes }: { changes: Change[] }) {
  const most = Math.max(1, ...changes.flatMap((c) => [c.beforePaise, c.nowPaise]));
  return (
    <>
      <div className="bar-key mt"><span className="k-out" style={{ marginLeft: 0 }} />Now<span className="k-before" />Before</div>
      <div className="glass list mt">
        {changes.map((c) => (
          <Fold key={c.name} icon={c.icon} title={c.name} text={`${c.timesNow ? Times(c.timesNow) : 'Not now'}, before ${c.timesBefore ? times(c.timesBefore) : 'never'}`} end={<Amt className="list-amount">{signed(whole(c.nowPaise - c.beforePaise))}</Amt>}>
            {([['Now', c.nowPaise, '#6A44D6'], ['Before', c.beforePaise, '#A99BD9']] as const).map(([name, paise, colour]) => <div key={name}>
              <div className="row soft"><span>{name}</span><Amt className="strong dark">{rupees(whole(paise))}</Amt></div>
              <span className="thing-bar slim gap-under" aria-hidden="true"><span style={{ width: `${(paise / most) * 100}%`, background: colour }} /></span>
            </div>)}
            <div className="sum">
              {whole(c.oftenPaise) !== 0 && <div className="row"><span className="soft">You paid {c.oftenPaise > 0 ? 'more often' : 'less often'}</span><Amt className="strong">{signed(whole(c.oftenPaise))}</Amt></div>}
              {whole(c.pricePaise) !== 0 && <div className="row"><span className="soft">Each payment was {c.pricePaise > 0 ? 'larger' : 'smaller'}</span><Amt className="strong">{signed(whole(c.pricePaise))}</Amt></div>}
              {c.shops.map((s) => <div key={s.name} className="row"><span className="soft cut">{s.name}, {s.timesNow ? times(s.timesNow) : 'not now'}</span><Amt className="strong">{signed(whole(s.nowPaise - s.beforePaise))}</Amt></div>)}
            </div>
            {c.categoryId !== null && <Link to={`/history?category=${c.categoryId}`} className="link row">See the entries</Link>}
          </Fold>
        ))}
      </div>
    </>
  );
}
