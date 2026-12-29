import { useState } from 'react';
import { Link } from 'react-router';
import { Amt, BackHeader, Box, Wait } from '../../components/ui';
import { dayMonth } from '../../lib/dates';
import { rupees, toPaise } from '../../lib/money';
import { useAfford } from '../../lib/plan';
import { POT } from '../../lib/pot';

/** Shows every part of the sum. It is a calculation, so it never says "buy it". */
export function Afford() {
  const afford = useAfford();
  const [price, setPrice] = useState('');
  if (!afford.data) return <div className="screen"><BackHeader title="Can I afford this?" /><Wait error={afford.error} retry={() => afford.refetch()} /></div>;
  const a = afford.data;
  const cost = Math.max(0, toPaise(price) ?? 0);
  const left = a.freePaise - cost;
  const big = rupees(Math.abs(left));
  const parts = ([['Bills', 'before then', a.billsPaise], ...(a.emisPaise ? [['EMIs', 'before then', a.emisPaise] as const] : []), ...(a.cardsPaise ? [['Credit cards', 'bills before then', a.cardsPaise] as const] : []), ...(a.sipsPaise ? [['Monthly SIPs', 'before then', a.sipsPaise] as const] : []), ['Goals', 'still to save this month', a.goalsPaise], [`The ${POT}`, 'kept aside', a.undiyalPaise], ['Daily limit', a.dailyLimitPaise ? <><Amt>{rupees(a.dailyLimitPaise)}</Amt> a day</> : 'not set', a.dailyPaise]] as const);
  return (
    <div className="screen">
      <BackHeader title="Can I afford this?" />
      <Box label="What does it cost?" money value={price} onChange={setPrice} />
      <section className="card" aria-live="polite">
        <h2 className="card-label">{left < 0 ? 'You would be short by' : cost ? 'Free after buying it' : 'Free to spend'}</h2>
        <Amt block className={`big ${big.length > 8 ? 'long' : 'mid'}`}>{big}</Amt>
        <div className="card-line card-part"><span>Until {dayMonth(a.until)}</span><span>{a.salaryKnown ? 'the day before your salary' : 'the end of this month'}</span></div>
      </section>
      <section>
        <h2 className="title">How I get this</h2>
        <div className="glass list mt">
          <div><span className="cut"><span className="block label">You have</span><span className="block soft">Banks and cash</span></span><Amt className="list-amount">{rupees(a.havePaise)}</Amt></div>
          {parts.map(([name, text, paise]) => <div key={name}><span className="cut"><span className="block label">{name}</span><span className="block soft">{text}</span></span><Amt className="list-amount">{rupees(-paise)}</Amt></div>)}
          {cost > 0 && <div><span className="label">This</span><Amt className="list-amount">{rupees(-cost)}</Amt></div>}
          <div><span className="label">{left < 0 ? 'Short' : 'Free'}</span><Amt className={`list-amount${left < 0 ? ' loss' : ''}`}>{rupees(left)}</Amt></div>
        </div>
        {!a.salaryKnown && <p className="note"><Link to="/plan/bills/new?salary=1" className="link-text">Add your salary</Link>, and I count up to the day before it comes.</p>}
      </section>
    </div>
  );
}
