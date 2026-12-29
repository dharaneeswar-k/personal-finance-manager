import { useState } from 'react';
import { useSearchParams } from 'react-router';
import { Amt, BackHeader, Box, Chips, DateBox, DayBox, Problem, Switch, useBack, useSave, Wait } from '../../components/ui';
import { api, refreshAll, type Account } from '../../lib/api';
import { usable, useAccounts } from '../../lib/data';
import { dayShort, fullDay, indiaToday, nextOnDay } from '../../lib/dates';
import { whole, type Scheme } from '../../lib/invest';
import { commas, rupees, toPaise } from '../../lib/money';
import { toCount } from './AddHolding';
import { FundSearch } from './FundSearch';

/** A fund he buys every month. New, or one that is already running. */
export function AddSip() {
  const accounts = useAccounts();
  if (!accounts.data) return <div className="screen"><BackHeader title="Add a SIP" /><Wait error={accounts.error} retry={() => accounts.refetch()} /></div>;
  return <Form banks={usable(accounts.data).filter((a) => a.type === 'BANK' || a.type === 'WALLET')} />;
}

function Form({ banks }: { banks: Account[] }) {
  const back = useBack();
  const today = indiaToday();
  const { busy, error, setError, save } = useSave();
  const [name, setName] = useState('');
  const [scheme, setScheme] = useState<Scheme | null>(null);
  const [amount, setAmount] = useState(commas(useSearchParams()[0].get('amount') ?? ''));
  const [day, setDay] = useState(5); // a day many SIPs use
  const next = nextOnDay(day, today);
  const [bank, setBank] = useState(banks[0]?.id ?? 0);
  const [running, setRunning] = useState(false);
  const [units, setUnits] = useState('');
  const [paid, setPaid] = useState('');
  const [first, setFirst] = useState('');
  const monthly = toPaise(amount) ?? 0, putIn = toPaise(paid) ?? 0, count = toCount(units);
  const worth = running && scheme && count ? Math.round(Number(count) * scheme.nav * 100) : null;
  const year = rupees(Math.max(0, monthly) * 12);
  const typed = (set: (v: string) => void) => (v: string) => { set(v); setError(''); };

  const submit = () => {
    if (!name.trim()) return setError('Search for your fund, or type its name.');
    if (monthly <= 0) return setError('Type the amount for each month.');
    if (!bank) return setError('Add a bank account in Settings first.');
    if (running && !count) return setError('Type the units you have. Your fund app shows them.');
    if (running && putIn <= 0) return setError('Type what you put in till now.');
    if (running && !first) return setError('Choose the day of your first SIP.');
    let id = 0;
    return save(async () => {
      id = (await api<{ id: number }>('/investments', 'POST', {
        type: 'FUND', name, code: scheme?.code, sip: { amountPaise: monthly, day, accountId: bank, nextDue: next },
        buy: running ? { quantity: count, costPaise: putIn, date: first, accountId: bank } : undefined,
      })).id;
    }, 'SIP saved', { after: () => back('/investments/sips'), undo: running ? undefined : () => api(`/investments/${id}/sip`, 'DELETE').then(() => refreshAll()) });
  };

  return (
    <form className="screen" onSubmit={(e) => { e.preventDefault(); void submit(); }}>
      <BackHeader title="Add a SIP" />
      <FundSearch name={name} chosen={scheme} onName={(v) => { typed(setName)(v); setScheme(null); }} onChoose={(s) => { setScheme(s); typed(setName)(s.name); }} />
      <section className="stack">
        <Box label="Each month" money value={amount} onChange={(v) => typed(setAmount)(commas(v))} />
        <DayBox label="Day of the month" value={day} onChange={setDay} />
        <p className="soft">The next one is on {fullDay(next)}{day > 28 && '. In a short month it is the last day'}.</p>
      </section>
      <section><h2 className="label gap-under">From which bank?</h2><Chips label="From which bank?" small items={banks} value={bank} onChange={setBank} /></section>
      <div className="stack">
        <Switch on={running} onChange={(on) => { setRunning(on); setError(''); }} title="It is already running" detail="Then I add the units you have till now" />
        {running && <>
          <div className="halves"><Box label="Units till now" number value={units} onChange={typed(setUnits)} /><Box label="You put in" money value={paid} onChange={(v) => typed(setPaid)(commas(v))} /></div>
          <DateBox label="First SIP on" value={first} max={today} onChange={typed(setFirst)} />
        </>}
      </div>
      <section aria-live="polite" className="card">
        <div className="card-label">You put in each year</div>
        <Amt block className={`big ${year.length > 13 ? 'longest' : year.length > 9 ? 'long' : 'mid'}`}>{year}</Amt>
        <div className="card-line card-part">{worth !== null
          ? <><span>Worth today</span><Amt>{rupees(whole(worth))}</Amt></>
          : <><span>Next SIP</span><span>{dayShort(next)}</span></>}</div>
      </section>
      <div className="last">
        <Problem text={error} />
        <button type="submit" className="wide" disabled={busy}>Save SIP</button>
        <p className="note centre-text">I ask you on the day, and one tap adds the units. A SIP is not spending, your daily limit stays the same.</p>
      </div>
    </form>
  );
}
