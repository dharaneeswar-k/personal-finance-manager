import { useState } from 'react';
import { Link } from 'react-router';
import { Icon } from '../../components/Icon';
import { Amt, BackHeader, Wait } from '../../components/ui';
import { useCoach, type Save } from '../../lib/coach';
import { whole } from '../../lib/invest';
import { rupees } from '../../lib/money';

/** He is only compared with himself: his usual week, next to his own cheaper weeks. */
export function SavePage() {
  const save = useCoach<Save>('save');
  const [off, setOff] = useState<number[]>([]);
  const d = save.data;
  if (!d) return <div className="screen"><BackHeader title="Where can I save?" /><Wait error={save.error} retry={() => save.refetch()} /></div>;
  if (!d.items.length) return (
    <div className="screen"><BackHeader title="Where can I save?" />
      <div className="glass empty"><div className="label">{d.weeks < 4 ? 'I need 4 weeks of entries' : 'Your weeks are very even'}</div>
        <p className="soft">{d.weeks < 4 ? `You have ${d.weeks}. Then I put your usual week next to your own cheaper weeks.` : 'No category jumps up and down. Look at the payments that come back every month.'}</p>
        <Link to="/coach/learned" className="link row">Payments that come back</Link></div></div>
  );
  const on = d.items.filter((i) => !off.includes(i.categoryId)), month = on.reduce((s, i) => s + i.weeks.perMonth, 0);
  const big = rupees(month);
  return (
    <div className="screen">
      <BackHeader title="Where can I save?" />
      <section className="card" aria-live="polite">
        <h2 className="card-label">You can keep in a month</h2>
        <Amt block className={`big ${big.length > 8 ? 'long' : 'mid'}`}>{big}</Amt>
        <div className="card-line card-part"><span>In one year</span><Amt>{rupees(month * 12)}</Amt></div>
      </section>
      <section>
        <h2 className="title">If every week was like your cheaper weeks</h2>
        <div className="glass list mt">
          {d.items.map((i) => {
            const chosen = !off.includes(i.categoryId);
            return (
              <button key={i.categoryId} type="button" className="pic-row" role="switch" aria-checked={chosen} onClick={() => setOff(chosen ? [...off, i.categoryId] : off.filter((c) => c !== i.categoryId))}>
                <Icon name={i.icon} />
                <span className="grow"><span className="block label cut">{i.name}</span><span className="block soft">A week: <Amt>{rupees(whole(i.weeks.usual))}</Amt>, cheaper <Amt>{rupees(whole(i.weeks.better))}</Amt></span>{i.shop && <span className="block soft">Most of it is {i.shop}</span>}<Amt className="block strong">{rupees(i.weeks.perMonth)} a month</Amt></span>
                <span className="track"><span /></span>
              </button>
            );
          })}
        </div>
        <p className="note">Switch off what you do not want to change. Cheaper weeks: the lower half of your last {d.items[0]!.weeks.of} weeks, so you did it already. Bills are not in this.</p>
      </section>
      <Link to="/coach/challenge" className="wide last">Try it for one week</Link>
    </div>
  );
}
