import { Icon } from '../../components/Icon';
import { Amt, BackHeader, Problem, useSave, Wait } from '../../components/ui';
import { api } from '../../lib/api';
import { startChallenge, useCoach, type Challenge, type Challenges } from '../../lib/coach';
import { dayMonth, dayShort } from '../../lib/dates';
import { Say } from './pieces';

const STATE = { RUNNING: 'Running', WON: 'Won', LOST: 'Not this time' };

/** One small goal for seven days, made from his own weeks. After a win the next one is a little harder. */
export function ChallengePage() {
  const all = useCoach<Challenges>('challenges');
  const { busy, error, save } = useSave();
  const c = all.data;
  return (
    <div className="screen">
      <BackHeader title="One week challenge" />
      {!c ? <Wait error={all.error} retry={() => all.refetch()} /> : <>
        {c.now && <Running c={c.now} />}
        <Problem text={error} />
        {c.now && <button type="button" className="link danger" disabled={busy} onClick={() => save(() => api(`/coach/challenges/${c.now!.id}`, 'DELETE'), 'Stopped')}>Stop this one</button>}
        {(!c.now || c.now.state !== 'RUNNING') && (c.ideas.length > 0 ? <section>
          <h2 className="title">Choose one for 7 days</h2>
          <div className="glass list mt">{c.ideas.map((i) => (
            <div key={i.title} className="pic-row"><Icon name={i.icon} /><span className="grow"><span className="block label"><Say>{i.title}</Say></span><span className="block soft"><Say>{i.text}</Say></span></span>
              <button type="button" className="chip small on" aria-label={`Start: ${i.title}`} disabled={busy} onClick={() => save(() => startChallenge(i), 'Your week has started')}>Start</button></div>
          ))}</div>
          <p className="note">It starts today. The goal comes from your own weeks, so it is possible. Bills do not count.</p>
        </section> : <div className="glass empty"><div className="label">I need 2 weeks of entries first</div><p className="soft">Then the goal comes from your own weeks.</p></div>)}
        {c.past.length > 0 && <section>
          <h2 className="title">{c.won > 0 ? `You won ${c.won}` : 'Before'}</h2>
          <div className="glass list mt">{c.past.map((p) => <div key={p.id}><span className="grow"><span className="block label"><Say>{p.title}</Say></span><span className="block soft">{dayShort(p.starts)} to {dayShort(p.ends)}, <Say>{p.text.toLowerCase()}</Say></span></span><span className={p.state === 'WON' ? 'label in' : 'soft'}>{STATE[p.state]}</span></div>)}</div>
        </section>}
      </>}
    </div>
  );
}

function Running({ c }: { c: Challenge }) {
  const part = c.kind === 'WITHOUT' ? (7 - c.daysLeft) / 7 : c.target ? c.done / c.target : 0;
  return (
    <section className="card">
      <h2 className="card-label">{c.state === 'RUNNING' ? `Until ${dayMonth(c.ends)}` : STATE[c.state]}</h2>
      <div className="big longest"><Say>{c.title}</Say></div>
      <div className="card-bar" aria-hidden="true"><div style={{ width: `${Math.min(100, Math.round(part * 100))}%` }} /></div>
      <div className="card-line"><span><Say>{c.text}</Say></span><Amt>{c.daysLeft === 1 ? 'Last day' : `${c.daysLeft} days left`}</Amt></div>
    </section>
  );
}
