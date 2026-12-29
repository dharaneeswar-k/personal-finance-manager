import { SumLine } from '../../components/SumLine';
import { Amt, BackHeader, Wait } from '../../components/ui';
import { dayMonth } from '../../lib/dates';
import { rupees, signed } from '../../lib/money';
import { usePast } from '../../lib/payday';
import { POT } from '../../lib/pot';

/** How each salary went, the newest first. */
export function PastMonths() {
  const past = usePast();
  return (
    <div className="screen">
      <BackHeader title="How my months went" />
      {!past.data ? <Wait error={past.error} retry={() => past.refetch()} /> : past.data.length === 0 ? <div className="glass empty"><div className="label">No month has ended yet</div><p className="soft">When your next salary comes, I show here how this one went.</p></div>
        : past.data.map((m) => {
          const over = m.spentPaise - m.poolPaise;
          return (
            <section key={m.id}>
              <h2 className="title">{dayMonth(m.from)} to {dayMonth(m.until)}</h2>
              <div className="glass list mt">
                <SumLine name="Money you started with" amount={rupees(m.salaryPaise)} />
                <SumLine name="Saved and invested" text={`${Math.round((m.savedPaise * 100) / m.salaryPaise)}% of it`} amount={rupees(m.savedPaise)} />
                <SumLine name="Daily spending" text={<>You planned <Amt>{rupees(m.poolPaise)}</Amt></>} amount={rupees(m.spentPaise)} bad={over > 0} />
                {m.intoPotPaise !== 0 && <SumLine name={m.intoPotPaise > 0 ? `Into the ${POT}` : `From the ${POT}`} amount={signed(m.intoPotPaise)} />}
                {m.unusedPaise > 0 && <SumLine name="Not used" text="Still in your bank" amount={rupees(m.unusedPaise)} />}
              </div>
              {m.notDonePaise > 0 && <p className="note"><Amt>{rupees(m.notDonePaise)}</Amt> was planned to put aside, but not ticked.</p>}
            </section>
          );
        })}
    </div>
  );
}
