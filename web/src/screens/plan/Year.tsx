import { useState } from 'react';
import { Amt, BackHeader, Box, DateBox, Problem, useSave, Wait } from '../../components/ui';
import { api } from '../../lib/api';
import { addDays, indiaToday, shortDay } from '../../lib/dates';
import { rupees, toPaise } from '../../lib/money';
import { useYear } from '../../lib/plan';

/** Festivals, insurance and trips: known early, so they do not hurt one month. */
export function YearPlan() {
  const year = useYear();
  const { busy, error, setError, save } = useSave();
  const [name, setName] = useState('');
  const [amount, setAmount] = useState('');
  const [due, setDue] = useState(() => addDays(indiaToday(), 90));
  if (!year.data) return <div className="screen"><BackHeader title="Big costs this year" /><Wait error={year.error} retry={() => year.refetch()} /></div>;
  const { totalPaise, perMonthPaise, costs } = year.data;
  const add = () => {
    const paise = toPaise(amount);
    if (!name.trim()) return setError('Give it a name.');
    if (!paise || paise < 0) return setError('Type an amount above ₹0.');
    if (!due) return setError('Choose a date.');
    return save(() => api('/year', 'POST', { name, amountPaise: paise, dueOn: due }), 'Added', { after: () => { setName(''); setAmount(''); } });
  };
  return (
    <div className="screen">
      <BackHeader title="Big costs this year" />
      {perMonthPaise > 0 && <section className="card">
        <h2 className="card-label">Put aside each month</h2>
        <Amt block className={`big ${rupees(perMonthPaise).length > 8 ? 'long' : 'mid'}`}>{rupees(perMonthPaise)}</Amt>
        <div className="card-line card-part"><span>All of them together</span><Amt>{rupees(totalPaise)}</Amt></div>
      </section>}
      {costs.length ? <div className="glass list">
        {costs.map((c) => (
          <div key={c.id} className="fold">
            <div className="row"><div className="cut"><div className="label cut">{c.name}</div><div className="soft">{c.done ? 'Paid' : <>{shortDay(c.dueOn)}, <Amt>{rupees(c.perMonthPaise)}</Amt> a month{!!c.setAsidePaise && <>, <Amt>{rupees(c.setAsidePaise)}</Amt> ready</>}</>}</div></div><Amt className="list-amount">{rupees(c.amountPaise)}</Amt></div>
            <div className="links">
              <button type="button" className="link" disabled={busy} onClick={() => save(() => api(`/year/${c.id}`, 'PUT', { ...c, done: !c.done }), 'Saved')}>{c.done ? 'Not paid yet' : 'Paid'}</button>
              <button type="button" className="link danger" aria-label={`Remove ${c.name}`} disabled={busy} onClick={() => save(() => api(`/year/${c.id}`, 'DELETE'), 'Removed', { undo: () => api('/year', 'POST', c) })}>Remove</button>
            </div>
          </div>
        ))}
      </div> : <div className="glass empty"><div className="label">Nothing planned yet</div><p className="soft">Add Pongal, Deepavali, insurance or a trip. I will split it into small monthly amounts.</p></div>}
      <form className="stack" onSubmit={(e) => { e.preventDefault(); void add(); }}>
        <h2 className="title">Add a cost</h2>
        <Box label="Name" value={name} onChange={(v) => { setName(v); setError(''); }} maxLength={40} placeholder="Deepavali, bike insurance" />
        <Box label="Amount" money value={amount} onChange={(v) => { setAmount(v); setError(''); }} />
        <DateBox label="When" value={due} onChange={setDue} />
        <Problem text={error} />
        <button type="submit" className="wide" disabled={busy}>Save cost</button>
      </form>
    </div>
  );
}
