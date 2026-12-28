import { useState, type ReactNode } from 'react';
import { Link, useSearchParams } from 'react-router';
import { Amt, BackHeader, Box, Problem, Switch } from '../../components/ui';
import { WorthLine } from '../../components/WorthLine';
import { indiaToday } from '../../lib/dates';
import { maturityDate, whole } from '../../lib/invest';
import { commas, rupees, toPaise } from '../../lib/money';
import { costLater, inTodaysMoney, monthlyFor, onceFor, onceYears, sipYears, type YearRow } from '../../lib/sip';

type Mode = 'sip' | 'once' | 'goal';
const MODES: { id: Mode; name: string }[] = [{ id: 'sip', name: 'Monthly' }, { id: 'once', name: 'One time' }, { id: 'goal', name: 'For a goal' }];
const ASK = { sip: 'Each month', once: 'You put in once', goal: 'You need' };
/** 7.5 for "7.5", null when it is not a number from 0 to most. */
const percent = (text: string, most: number) => (/^\d{1,2}(\.\d{0,2})?$/.test(text) && Number(text) <= most ? Number(text) : null);
const short = (n: number) => String(Math.round(n * 100) / 100);
const CRORE = 1_00_00_000_00;
/** Whole rupees. From ₹10 crore on: ₹81.07 crore, because nobody can read more digits than that. */
const show = (paise: number) => (paise < 10 * CRORE ? rupees(whole(paise)) : `${rupees(paise < 1000 * CRORE ? Math.round((paise / CRORE) * 100) : Math.round(paise / CRORE) * 100)} crore`);
const plus = (paise: number) => `${paise < 0 ? '−' : paise > 0 ? '+' : ''}${show(Math.abs(paise))}`;
const years = (n: number) => `${n} ${n === 1 ? 'year' : 'years'}`;

/** What a SIP or one payment can become, and what a goal needs each month. The return is his guess: a sum, never a promise. */
export function SipCalculator() {
  const [mode, setMode] = useState<Mode>('sip');
  const [amounts, setAmounts] = useState({ sip: commas(useSearchParams()[0].get('amount') ?? '5000'), once: '1,00,000', goal: '10,00,000' });
  const [time, setTime] = useState('10');
  const [rate, setRate] = useState('12');
  const [raise, setRaise] = useState('0');
  const [prices, setPrices] = useState('6');
  const [later, setLater] = useState(false);
  const amount = toPaise(amounts[mode]) ?? 0, n = Number(time), r = percent(rate, 30), up = mode === 'once' ? 0 : percent(raise || '0', 50), inflation = percent(prices || '0', 20);
  const wrong = amount <= 0 ? 'Type an amount.' : mode === 'sip' && amount > 1_000_000_00 ? 'Type up to ₹10,00,000 a month.' : !(n >= 1 && n <= 40) ? 'Type 1 to 40 years.'
    : r === null ? 'Type a return from 0 to 30%.' : up === null ? 'Type a raise from 0 to 50%.' : inflation === null ? 'Type 0 to 20% for prices.' : '';
  const box = (label: string, value: string, set: (v: string) => void, unit: string) => <Box label={label} number unit={unit} value={value} onChange={(v) => set(unit === '%' ? v.replace(',', '.').slice(0, 5) : v.replace(/\D/g, '').slice(0, 2))} />;
  return (
    <div className="screen">
      <BackHeader title="SIP calculator" />
      <div role="group" aria-label="What to work out" className="glass parts">
        {MODES.map((m) => <button key={m.id} type="button" aria-pressed={mode === m.id} onClick={() => setMode(m.id)}>{m.name}</button>)}
      </div>
      <section className="stack">
        <Box label={ASK[mode]} money value={amounts[mode]} onChange={(v) => setAmounts({ ...amounts, [mode]: commas(v) })} />
        <div className="halves">{box('For how long', time, setTime, 'years')}{box('Return a year', rate, setRate, '%')}</div>
        <div className="halves">{mode !== 'once' && box('Raise it each year', raise, setRaise, '%')}{box('Prices go up a year', prices, setPrices, '%')}</div>
        {mode === 'goal' && !wrong && inflation! > 0 && <Switch on={later} onChange={setLater} title="This is today's price" detail={<><Amt>{rupees(amount)}</Amt> today is <Amt>{show(costLater(amount, n, inflation!))}</Amt> in {years(n)}</>} />}
      </section>
      {wrong ? <Problem text={wrong} /> : <Result key={mode} mode={mode} amount={mode === 'goal' && later ? whole(costLater(amount, n, inflation!)) : amount} years={n} rate={r!} raise={up!} prices={inflation!} />}
      <p className="soft last">The return is your guess, not a promise. Funds go up and down, and you can lose money. Tax and charges are not counted.</p>
    </div>
  );
}

type Sum = { mode: Mode; amount: number; years: number; rate: number; raise: number; prices: number };

function Result({ mode, amount, years: n, rate, raise, prices }: Sum) {
  const [open, setOpen] = useState<'years' | 'sum' | null>(null);
  const plan = { years: n, rate, raise };
  const monthly = mode === 'goal' ? monthlyFor(amount, plan) : amount;
  const rows = mode === 'once' ? onceYears(amount, n, rate) : sipYears({ ...plan, monthlyPaise: monthly });
  const end = rows.at(-1)!, today = indiaToday();
  const big = mode === 'goal' ? rupees(monthly) : show(end.worthPaise);
  const link = (id: 'years' | 'sum', text: string) => <button type="button" className="link" aria-expanded={open === id} onClick={() => setOpen(open === id ? null : id)}>{text}</button>;
  return <>
    <section aria-live="polite" className="card">
      <h2 className="card-label">{mode === 'goal' ? <>For <Amt>{rupees(amount)}</Amt> in {years(n)}, each month</> : `In ${years(n)} you can have`}</h2>
      <Amt block className={`big ${big.length > 10 ? 'long' : 'mid'}`}>{big}</Amt>
      <div className="fd-line">
        <div><div className="card-small">You put in</div><Amt block className="card-value">{show(end.putInPaise)}</Amt></div>
        <div><div className="card-small">Growth</div><Amt block className="card-value">{plus(whole(end.worthPaise) - whole(end.putInPaise))}</Amt></div>
      </div>
    </section>
    {prices > 0 && mode !== 'goal' && <p className="soft">If prices go up {prices}% a year, that will buy what <Amt className="strong dark">{show(inTodaysMoney(end.worthPaise, n, prices))}</Amt> buys today.</p>}
    {mode !== 'once' && <Link to={`/investments/add/sip?amount=${monthly / 100}`} className="wide">Add this SIP</Link>}

    <section>
      <h2 className="title">Year by year</h2>
      <div className="glass thing mt">
        <WorthLine ahead label="Year by year" text={show} line={[{ date: today, amountPaise: mode === 'once' ? amount : 0 }, ...rows.map((y) => ({ date: maturityDate(today, y.year * 12), amountPaise: y.worthPaise }))]}
          under={[mode === 'once' ? amount : 0, ...rows.map((y) => y.putInPaise)]} day={(_, i) => (i ? `After ${years(i)}` : 'Today')}>
          {(i) => <p className="bar-key"><span className="k-out" />Worth<span className="k-in k-next" />You put in <Amt className="strong dark">{show(i ? rows[i - 1]!.putInPaise : mode === 'once' ? amount : 0)}</Amt></p>}
        </WorthLine>
        <div className="links">{link('years', 'Every year')}{link('sum', 'How I get this')}</div>
      </div>
      {open === 'years' && <Table rows={rows} monthly={mode !== 'once' && raise > 0} />}
      {open === 'sum' && <Steps mode={mode} amount={mode === 'once' ? amount : monthly} years={n} rate={rate} raise={raise} end={end} />}
    </section>
    <WhatIf mode={mode} amount={amount} years={n} rate={rate} raise={raise} worth={end.worthPaise} />
  </>;
}

const Table = ({ rows, monthly }: { rows: YearRow[]; monthly: boolean }) => (
  <div className="glass thing table mt"><table className="numbers">
    <thead><tr><th>Year</th>{monthly && <th>A month</th>}<th>Put in</th><th>Worth</th></tr></thead>
    <tbody>{rows.map((y) => <tr key={y.year}><th scope="row">{y.year}</th>{monthly && <td><Amt>{rupees(y.monthlyPaise)}</Amt></td>}<td><Amt>{show(y.putInPaise)}</Amt></td><td><Amt>{show(y.worthPaise)}</Amt></td></tr>)}</tbody>
  </table></div>
);

const Line = ({ name, text, amount }: { name: ReactNode; text: ReactNode; amount: string }) => (
  <div><span className="cut"><span className="block label cut">{name}</span><span className="block soft cut">{text}</span></span><Amt className="list-amount">{amount}</Amt></div>
);

/** The first two steps with his own numbers, so he can check them on paper. */
function Steps({ mode, amount, years: n, rate, raise, end }: Omit<Sum, 'prices'> & { end: YearRow }) {
  const once = mode === 'once', each = once ? rate : rate / 12, grow = 1 + each / 100;
  const first = Math.round(amount * grow), second = Math.round((amount * grow + (once ? 0 : amount)) * grow);
  const unit = once ? 'Year' : 'Month', last = once ? n : n * 12;
  return <>
    <div className="glass list mt">
      {!once && <div><span className="cut"><span className="block label">Growth in a month</span><span className="block soft">{short(rate)}% a year, in 12 parts</span></span><span className="list-amount">{short(each)}%</span></div>}
      <Line name={`${unit} 1`} text={<><Amt>{rupees(amount)}</Amt>, then {short(each)}% more</>} amount={rupees(first)} />
      {last > 1 && <Line name={`${unit} 2`} text={<><Amt>{rupees(first)}</Amt>{!once && <> + <Amt>{rupees(amount)}</Amt></>}, then {short(each)}% more</>} amount={rupees(second)} />}
      {last > 2 && <Line name={`${unit} ${last}`} text={`The same, ${last} times`} amount={show(end.worthPaise)} />}
    </div>
    {raise > 0 && !once && <p className="note">After every 12 months you put in {short(raise)}% more, in whole rupees.</p>}
    {mode === 'goal' && <p className="note"><Amt>{rupees(amount)}</Amt> is the smallest whole amount a month that reaches your goal.</p>}
  </>;
}

/** The same sum with one thing changed. Numbers only, he decides. */
function WhatIf({ mode, amount, years: n, rate, raise, worth }: Omit<Sum, 'prices'> & { worth: number }) {
  const lower = Math.round((rate - 4) * 100) / 100;
  const more = amount < 2_000_00 ? 100_00 : amount <= 10_000_00 ? 500_00 : 1_000_00;
  const rows: { name: ReactNode; text: ReactNode; amount: string }[] = [];
  if (mode === 'goal') {
    const add = (name: string, text: string, paise: number) => rows.push({ name, text, amount: rupees(paise) });
    if (!raise) add('Raise it 10% every year', 'You start with this each month', monthlyFor(amount, { years: n, rate, raise: 10 }));
    if (n > 1) add('Start one year later', 'Then you need this each month', monthlyFor(amount, { years: n - 1, rate, raise }));
    if (lower > 0) add(`It grows only ${short(lower)}%`, 'Then you need this each month', monthlyFor(amount, { years: n, rate: lower, raise }));
    add('All at once, today', 'One payment', onceFor(amount, n, rate));
  } else {
    const total = (change: { amount?: number; years?: number; rate?: number; raise?: number }) => {
      const c = { amount, years: n, rate, raise, ...change };
      return (mode === 'once' ? onceYears(c.amount, c.years, c.rate) : sipYears({ ...c, monthlyPaise: c.amount })).at(-1)!.worthPaise;
    };
    const add = (name: ReactNode, then: number) => rows.push({ name, text: <><Amt>{show(then)}</Amt> in all</>, amount: plus(then - worth) });
    if (mode === 'sip') add(<><Amt>{rupees(more)}</Amt> more each month</>, total({ amount: amount + more }));
    if (mode === 'sip' && !raise) add('Raise it 10% every year', total({ raise: 10 }));
    if (n <= 35) add('Keep it 5 more years', total({ years: n + 5 }));
    if (n > 1) add('Start one year later', total({ years: n - 1 }));
    if (lower > 0) add(`It grows only ${short(lower)}%`, total({ rate: lower }));
  }
  return <section><h2 className="title">What if</h2><div className="glass list mt">{rows.map((row, i) => <Line key={i} {...row} />)}</div></section>;
}
