import { Link } from 'react-router';
import { Icon } from '../../components/Icon';
import { Amt, BackHeader, Wait } from '../../components/ui';
import { useCoach, type Learned } from '../../lib/coach';
import { dayMonth } from '../../lib/dates';
import { whole } from '../../lib/invest';
import { rupees } from '../../lib/money';
import { Fold, NextStep, Say, Sum } from './pieces';

const EVERY = { WEEK: 'Every week', MONTH: 'Every month', YEAR: 'Every year' };
const REPEATS = { MONTH: 'MONTHLY', YEAR: 'YEARLY' };

/** Only what is really in his entries: a habit is shown when it is too clear to be luck. */
export function LearnedPage() {
  const learned = useCoach<Learned>('learned');
  const l = learned.data;
  return (
    <div className="screen">
      <BackHeader title="What I learned" />
      {!l ? <Wait error={learned.error} retry={() => learned.refetch()} /> : <>
        {l.habits.length > 0 ? <section>
          <h2 className="title">Your habits</h2>
          <div className="glass list mt">{l.habits.map((h) => <Fold key={h.id} icon={h.icon} title={<Say>{h.title}</Say>} text={<Say>{h.text}</Say>}><Sum lines={h.sum} /><NextStep next={h.next} /></Fold>)}</div>
          <p className="note">From your last {l.weeks} {l.weeks === 1 ? 'week' : 'weeks'}. I show a habit only when it is too clear to be luck.</p>
        </section> : <div className="glass empty"><div className="label">No habit is clear yet</div><p className="soft">{l.weeks ? `I have ${l.weeks} ${l.weeks === 1 ? 'week' : 'weeks'} of entries.` : 'I need whole weeks of entries.'} Add every payment, then I see more.</p></div>}

        {l.repeats.length > 0 && <section>
          <h2 className="title">Payments that come back</h2>
          <div className="glass list mt">{l.repeats.map((r) => (
            <div key={r.shop + r.every} className="pic-row"><Icon name={r.icon} /><span className="grow"><span className="block label cut">{r.shop}</span><span className="block soft">{EVERY[r.every]}, next about {dayMonth(r.next)}</span>
              {r.beforePaise !== null && <span className="block soft">Before <Amt>{rupees(r.beforePaise)}</Amt></span>}
              {!r.known && r.every !== 'WEEK' && <Link to={`/plan/bills/new?name=${encodeURIComponent(r.shop)}&amount=${r.amountPaise}&due=${r.next}&repeats=${REPEATS[r.every]}`} className="link row">Add it as a bill</Link>}</span>
              <Amt className="list-amount">{rupees(r.amountPaise)}</Amt></div>
          ))}</div>
          <p className="note">Together about <Amt>{rupees(whole(l.repeatsPerMonthPaise))}</Amt> a month.</p>
        </section>}

        {l.later.length > 0 && <section>
          <h2 className="title">What I learn next</h2>
          <div className="glass list mt">{l.later.map((x) => <div key={x.text}><span className="grow">{x.text}</span><span className="soft">{x.weeks > 0 ? `in ${x.weeks} ${x.weeks === 1 ? 'week' : 'weeks'}` : 'soon'}</span></div>)}</div>
        </section>}
      </>}
    </div>
  );
}
