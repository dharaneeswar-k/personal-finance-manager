import { BackHeader, Wait } from '../../components/ui';
import { useCoach, type Health, type State } from '../../lib/coach';
import { Fold, Mark, NextStep, Say, Sum } from './pieces';

const ORDER: State[] = ['LOOK', 'UNKNOWN', 'GOOD'];

/** A check of his money: each one with its value, what is good, the sum, and one next step. */
export function HealthPage() {
  const health = useCoach<Health>('health');
  const h = health.data;
  return (
    <div className="screen">
      <BackHeader title="Money health" />
      {!h ? <Wait error={health.error} retry={() => health.refetch()} /> : <>
        <section className="card">
          <h2 className="card-label">{h.known ? 'Good now' : 'I cannot say yet'}</h2>
          <div className="big mid">{h.good} of {h.known || h.checks.length}</div>
          {h.known > 0 && <div className="card-bar" aria-hidden="true"><div style={{ width: `${Math.round((h.good / h.known) * 100)}%` }} /></div>}
          {h.known < h.checks.length && <div className="card-line"><span>{h.checks.length - h.known} not known yet</span></div>}
        </section>
        <div className="glass list">
          {[...h.checks].sort((a, b) => ORDER.indexOf(a.state) - ORDER.indexOf(b.state)).map((c) => (
            <Fold key={c.id} title={c.name} text={<><Say>{c.value}</Say>. Good is {c.goal}</>} end={<Mark state={c.state} />}>
              <Sum lines={c.sum} />
              <NextStep next={c.next} />
            </Fold>
          ))}
        </div>
        <p className="note">These limits are common rules of thumb, not a law. Your life can be different.</p>
      </>}
    </div>
  );
}
