import { useState } from 'react';
import { useSearchParams } from 'react-router';
import { Icon } from '../../components/Icon';
import { Amt, BackHeader, Box, Problem, Wait } from '../../components/ui';
import { monthName } from '../../lib/dates';
import { whole } from '../../lib/invest';
import { months, useAskFor, type Order } from '../../lib/loans';
import { commas, rupees, toPaise } from '../../lib/money';

/** Some money extra each month: which loan gets it first? Both ways next to each other, he chooses. */
export function LoanOrder() {
  const [extra, setExtra] = useState(commas(String(Math.round(Number(useSearchParams()[0].get('extra')) / 100) || 1000)));
  const [way, setWay] = useState<'rate' | 'smallest'>('rate');
  const paise = toPaise(extra || '0') ?? 0;
  const { data: o, error } = useAskFor<Order>(`/loans/order?extraPaise=${paise}`);
  if (o?.loans === 0) return <div className="screen"><BackHeader title="Which loan first?" /><div className="glass empty"><div className="label">You have no loan to pay</div></div></div>;
  const plan = o?.[way], saved = o ? o.now.interestPaise - plan!.interestPaise : 0;
  const between = o ? whole(o.smallest.interestPaise - o.rate.interestPaise) : 0;
  return (
    <div className="screen">
      <BackHeader title="Which loan first?" />
      <section className="stack">
        <Box label="Extra money each month" money value={extra} onChange={(v) => setExtra(commas(v))} placeholder="0" />
        <div role="group" aria-label="Which one first" className="chips even">
          <button type="button" className="chip" aria-pressed={way === 'rate'} onClick={() => setWay('rate')}>Highest rate</button>
          <button type="button" className="chip" aria-pressed={way === 'smallest'} onClick={() => setWay('smallest')}>Smallest loan</button>
        </div>
      </section>
      {error ? <Problem text={error.message} /> : !o ? <Wait error={null} retry={() => {}} /> : <>
        <section className="card" aria-live="polite">
          <h2 className="card-label">You save in interest</h2>
          <Amt block className="big mid">{rupees(whole(Math.max(0, saved)))}</Amt>
          <div className="fd-line">
            <div><div className="card-small">Free of loans</div><div className="card-value">{monthName(plan!.freeOn)}</div></div>
            <div><div className="card-small">Earlier by</div><div className="card-value">{months(Math.max(0, o.now.months - plan!.months))}</div></div>
          </div>
        </section>
        <section>
          <h2 className="title">They end in this order</h2>
          <div className="glass list mt">
            {plan!.ends.map((e, i) => <div key={e.id} className="pic-row"><Icon name={e.icon} /><span className="grow"><span className="block label cut">{i + 1}. {e.name}</span><span className="block soft">Paid off in {monthName(e.on)}</span></span></div>)}
          </div>
          <p className="note">You pay all EMIs as now. The extra money goes to {way === 'rate' ? 'the loan with the highest rate' : 'the smallest loan'}. When a loan ends, its EMI helps the next one.</p>
          <p className="note">{between > 0 ? <>Highest rate first saves <Amt>{rupees(between)}</Amt> more than smallest first. Smallest first gives you one loan less sooner.</> : 'Here both ways save the same.'}</p>
        </section>
      </>}
    </div>
  );
}
