import { useState } from 'react';
import { Amt, BackHeader, DateBox, Problem, Switch } from '../../components/ui';
import { indiaToday, shortDay } from '../../lib/dates';
import { fdMaturity, maturityDate, whole } from '../../lib/invest';
import { rupees } from '../../lib/money';

export type FdInput = { accountId: number; amountPaise: number; rate: number; months: number; startDate: string; remind: boolean };
type Start = { bank: number; amount: string; rate: string; months: string; startDate: string; remind: boolean };
type Props = { banks: { id: number; name: string }[]; start: Start; busy?: boolean; problem?: string; onSave: (fd: FdInput) => void };

const commas = (text: string) => { const digits = text.replace(/\D/g, '').slice(0, 8); return digits ? Number(digits).toLocaleString('en-IN') : ''; };

/** The approved Add FD screen. Every value comes from ui-reference/add-fd.html. */
export function AddFdView({ banks, start, busy, problem, onSave }: Props) {
  const [bank, setBank] = useState(start.bank);
  const [amount, setAmount] = useState(start.amount);
  const [rate, setRate] = useState(start.rate);
  const [months, setMonths] = useState(start.months);
  const [startDate, setStartDate] = useState(start.startDate);
  const [remind, setRemind] = useState(start.remind);
  const [wrong, setWrong] = useState('');
  const paise = Number(amount.replaceAll(',', '')) * 100;
  const r = Math.min(Number(rate) || 0, 20), m = Math.min(Number(months) || 0, 120);
  const back = whole(fdMaturity(paise, r, m));
  const save = () => {
    if (!paise) return setWrong('Type the amount.');
    if (!/^\d{1,2}(\.\d{1,3})?$/.test(rate) || Number(rate) > 20) return setWrong('Type a rate from 0 to 20.');
    if (!Number(months) || Number(months) > 120) return setWrong('Type 1 to 120 months.');
    if (!startDate) return setWrong('Choose the day it started.');
    setWrong('');
    return onSave({ accountId: bank, amountPaise: paise, rate: r, months: m, startDate, remind });
  };
  return (
    <form className="screen" onSubmit={(e) => { e.preventDefault(); save(); }}>
      <BackHeader title="Add FD" />
      <section>
        <h2 className="label">Which bank?</h2>
        <div role="group" aria-label="Which bank?" className="thirds">
          {banks.map((b) => <button key={b.id} type="button" className="chip" aria-pressed={b.id === bank} onClick={() => setBank(b.id)}>{b.name}</button>)}
        </div>
      </section>
      <section className="stack">
        <div className="glass box"><label htmlFor="amount" className="block soft">Amount</label><div className="value"><span>₹</span><input id="amount" type="text" inputMode="numeric" autoComplete="off" value={amount} onChange={(e) => setAmount(commas(e.target.value))} /></div></div>
        <div className="halves">
          <div className="glass box"><label htmlFor="rate" className="block soft">Interest a year</label><div className="value"><input id="rate" type="text" inputMode="decimal" autoComplete="off" value={rate} onChange={(e) => setRate(e.target.value.replace(/[^0-9.]/g, '').slice(0, 5))} /><span>%</span></div></div>
          <div className="glass box"><label htmlFor="months" className="block soft">For how long</label><div className="value"><input id="months" type="text" inputMode="numeric" autoComplete="off" value={months} onChange={(e) => setMonths(e.target.value.replace(/\D/g, '').slice(0, 3))} /><span className="unit">months</span></div></div>
        </div>
        <DateBox label="Started on" value={startDate} max={indiaToday()} onChange={setStartDate} />
      </section>
      <section aria-live="polite" className="card">
        <div className="card-label">You get back</div>
        <Amt block className={`big ${rupees(back).length > 10 ? 'long' : 'mid'}`}>{rupees(back)}</Amt>
        <div className="fd-line">
          <div><div className="card-small">Interest earned</div><Amt block className="card-value">+{rupees(back - paise)}</Amt></div>
          <div><div className="card-small">Matures on</div><div className="card-value">{startDate ? shortDay(maturityDate(startDate, m)) : ''}</div></div>
        </div>
      </section>
      <Switch on={remind} onChange={setRemind} title="Remind me" detail="7 days before it matures" />
      <div className="last">
        <Problem text={wrong || problem || ''} />
        <button type="submit" className="wide" disabled={busy}>Save FD</button>
        <p className="note centre-text">Interest added every 3 months. Your bank may differ a little.</p>
      </div>
    </form>
  );
}
