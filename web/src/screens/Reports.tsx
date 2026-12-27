import { useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { Icon } from '../components/Icon';
import { Amt, BottomBar, Wait } from '../components/ui';
import { dayMonth, monthName, monthShort, shortDay, weekDay } from '../lib/dates';
import { rupees, signed } from '../lib/money';
import { useForecast, useReport, type Bar, type NetWorth, type Period, type Report, type Slice } from '../lib/report';

const PERIODS: { id: Period; name: string }[] = [{ id: 'WEEK', name: 'Week' }, { id: 'MONTH', name: 'Month' }, { id: 'YEAR', name: 'Year' }];
const LAST = { WEEK: 'last week', MONTH: 'last month', YEAR: 'last year' };
const whole = (paise: number) => rupees(Math.round(paise / 100) * 100);

function title(r: Report) {
  if (r.period === 'YEAR') return r.from.slice(0, 4);
  if (r.period === 'MONTH' && r.from.endsWith('-01')) return monthName(r.from);
  return `${dayMonth(r.from).replace(/(\w{3})\w*$/, '$1')} to ${shortDay(r.to)}`;
}
const barName = (b: Bar, period: Period) => (period === 'WEEK' ? weekDay(b.from) : period === 'YEAR' ? monthShort(b.from) : `${Number(b.from.slice(8))}–${Number(b.to.slice(8))}`);
const barLong = (b: Bar, period: Period) => (period === 'WEEK' ? dayMonth(b.from) : period === 'YEAR' && b.from.endsWith('-01') ? monthName(b.from) : `${dayMonth(b.from)} to ${dayMonth(b.to)}`);

export function Reports() {
  const [params, setParams] = useSearchParams();
  const period = PERIODS.find((p) => p.id === params.get('period'))?.id ?? 'MONTH';
  const report = useReport(period, params.get('date') ?? '');
  const go = (p: Period, date?: string) => setParams({ period: p, ...(date ? { date } : {}) }, { replace: true });
  const r = report.data;
  return (
    <div className="screen">
      <h1 className="title">Reports</h1>
      <div className="stack">
        <div role="group" aria-label="Period" className="chips even">
          {PERIODS.map((p) => <button key={p.id} type="button" className="chip" aria-pressed={p.id === period} onClick={() => go(p.id)}>{p.name}</button>)}
        </div>
        {r && <div className="row period">
          <button type="button" className="glass round" aria-label="Earlier" onClick={() => go(period, r.before)}><Icon name="line-back" /></button>
          <h2 className="label" aria-live="polite">{title(r)}</h2>
          <button type="button" className="glass round flip" aria-label="Later" disabled={!r.after} onClick={() => r.after && go(period, r.after)}><Icon name="line-back" /></button>
        </div>}
      </div>
      {r ? <Body key={r.from + r.period} r={r} /> : <Wait error={report.error} retry={() => report.refetch()} />}
      <BottomBar current="Reports" />
    </div>
  );
}

function Body({ r }: { r: Report }) {
  const nothing = !r.incomePaise && !r.spentPaise && !r.categories.length;
  const big = rupees(Math.abs(r.savedPaise));
  const diff = r.spentPaise - r.beforeSpentPaise;
  return <>
    <section className="card">
      <h2 className="card-label">{r.savedPaise < 0 ? 'Spent more than you got' : r.soFar ? 'Saved so far' : 'Saved'}</h2>
      <Amt block className={`big ${big.length > 8 ? 'long' : 'mid'}`}>{big}</Amt>
      <div className="card-line card-part"><span>Income <Amt>{rupees(r.incomePaise)}</Amt></span><span>Spent <Amt>{rupees(r.spentPaise)}</Amt></span></div>
      {r.savedPercent !== null && r.savedPercent >= 0 && <div className="card-line"><span>Savings rate</span><Amt>{r.savedPercent}% of income</Amt></div>}
    </section>
    {r.beforeSpentPaise > 0 && r.spentPaise > 0 && <p className="soft">{diff === 0 ? <>Same spending as {LAST[r.period]}.</> : <><Amt className="strong">{rupees(Math.abs(diff))}</Amt> {diff > 0 ? 'more' : 'less'} spent than {r.soFar ? `${LAST[r.period]} by this day` : LAST[r.period].replace('last', 'the') + ' before'}.</>}</p>}

    {r.period === 'MONTH' && r.soFar && <MonthEnd />}

    {nothing ? <div className="glass empty"><div className="label">Nothing here yet</div><p className="soft">Add what you spend and earn, and this fills up.</p></div> : <>
      <Bars r={r} />
      <Slices title="Where it went" items={r.categories} report={r} />
      {r.shops.length > 0 && <section>
        <h2 className="title">Top shops</h2>
        <div className="glass list mt">{r.shops.map((s) => (
          <Link key={s.name} to={`/history?q=${encodeURIComponent(s.name)}`}><span className="cut"><span className="block label cut">{s.name}</span><span className="block soft">{s.times === 1 ? '1 time' : `${s.times} times`}</span></span><Amt className="list-amount">{rupees(s.amountPaise)}</Amt></Link>
        ))}</div>
      </section>}
      <Slices title="Where it came from" items={r.sources} report={r} income />
    </>}
    <Worth w={r.netWorth} />
  </>;
}

/** A range, never one exact number. Nothing at all when the Python service is not running. */
function MonthEnd() {
  const { data: f } = useForecast(true);
  if (!f || f.state === 'OFF') return null;
  return (
    <div className="glass thing">
      <h2 className="label">By {dayMonth(f.monthEnd)}</h2>
      {f.state === 'WAIT'
        ? <p className="soft">I need {f.weeksNeeded} more {f.weeksNeeded === 1 ? 'week' : 'weeks'} of your spending to guess the month end.</p>
        : <><Amt block className="worth">{whole(f.lowPaise) === whole(f.highPaise) ? `About ${whole(f.usualPaise)}` : `${whole(f.lowPaise)} to ${whole(f.highPaise)}`}</Amt><p className="soft">My guess of what you will spend this month, most likely <Amt>{whole(f.usualPaise)}</Amt>. Bills that are due are in it.</p></>}
    </div>
  );
}

/** Two bars for each day, week or month. Tap one for its numbers; all numbers are also in the list. */
function Bars({ r }: { r: Report }) {
  const most = Math.max(1, ...r.bars.flatMap((b) => [b.incomePaise, b.spentPaise]));
  const [on, setOn] = useState(() => r.bars.reduce((best, b, i) => (b.spentPaise > r.bars[best]!.spentPaise ? i : best), 0));
  const [table, setTable] = useState(false);
  const b = r.bars[on]!;
  const height = (paise: number) => (paise <= 0 ? 0 : Math.max(2, (paise / most) * 100));
  return (
    <section>
      <h2 className="title">Income and spending</h2>
      <div className="glass thing mt">
        <div className="row"><span className="label" aria-live="polite">{barLong(b, r.period)}</span><span className="bar-key"><span className="k-in" />Income <span className="k-out" />Spent</span></div>
        <div className="row soft under"><span>Income <Amt className="strong in">{rupees(b.incomePaise)}</Amt></span><span>Spent <Amt className="strong dark">{rupees(b.spentPaise)}</Amt></span></div>
        <div className="bars" role="group" aria-label="Choose a bar">
          {r.bars.map((x, i) => (
            <button key={x.from} type="button" aria-pressed={i === on} aria-label={barLong(x, r.period)} onClick={() => setOn(i)}>
              <span className="pair"><span className="k-in" style={{ height: `${height(x.incomePaise)}%` }} /><span className="k-out" style={{ height: `${height(x.spentPaise)}%` }} /></span>
              <span className="bar-name">{r.period === 'YEAR' ? barName(x, r.period).slice(0, 1) : barName(x, r.period)}</span>
            </button>
          ))}
        </div>
        <button type="button" className="link" aria-expanded={table} onClick={() => setTable(!table)}>{table ? 'Hide the numbers' : 'Show all numbers'}</button>
        {table && <table className="numbers">
          <thead><tr><th scope="col">When</th><th scope="col">Income</th><th scope="col">Spent</th></tr></thead>
          <tbody>{r.bars.map((x) => <tr key={x.from}><th scope="row">{barName(x, r.period)}</th><td><Amt>{rupees(x.incomePaise)}</Amt></td><td><Amt>{rupees(x.spentPaise)}</Amt></td></tr>)}</tbody>
        </table>}
      </div>
    </section>
  );
}

function Slices({ title: heading, items, report: r, income }: { title: string; items: Slice[]; report: Report; income?: boolean }) {
  if (!items.length) return null;
  const most = Math.max(1, ...items.map((s) => s.amountPaise));
  return (
    <section>
      <h2 className="title">{heading}</h2>
      <div className="glass list mt">
        {items.map((s) => {
          const more = s.amountPaise - s.beforePaise;
          const body = <>
            <Icon name={s.icon} />
            <span className="grow">
              <span className="between label"><span className="cut">{s.name}</span><Amt>{rupees(s.amountPaise)}</Amt></span>
              <span className="thing-bar slim"><span style={{ width: `${Math.max(0, (s.amountPaise / most) * 100)}%`, background: income ? '#178A54' : s.colour }} /></span>
              <span className="between soft under"><span>{s.percent}%</span>{s.beforePaise > 0 && more !== 0 && <span><Amt>{whole(Math.abs(more))}</Amt> {more > 0 ? 'more' : 'less'} than {LAST[r.period]}</span>}</span>
            </span>
          </>;
          return s.id === null ? <Link key="none" to="/check" className="pic-row">{body}</Link>
            : <Link key={s.id} to={`/history?when=choose&category=${s.id}&from=${r.from}&to=${r.to}`} className="pic-row">{body}</Link>;
        })}
      </div>
    </section>
  );
}

function Worth({ w }: { w: NetWorth }) {
  const parts = ([['In your accounts', w.accountsPaise], ['Investments', w.investmentsPaise], ['Friends owe you', w.owedToMePaise], ['You owe friends', -w.iOwePaise]] as const).filter(([, p], i) => i === 0 || p !== 0);
  return (
    <section>
      <h2 className="title">What you are worth</h2>
      <div className="glass thing mt">
        <Amt block className="worth">{whole(w.totalPaise)}</Amt>
        <p className="soft">What you own, minus what you owe</p>
        {w.line.length > 1 && <Line line={w.line} />}
        <div className="worth-parts">{parts.map(([name, paise]) => <div key={name} className="between"><span className="soft">{name}</span><Amt className="label">{paise < 0 ? signed(Math.round(paise / 100) * 100) : whole(paise)}</Amt></div>)}</div>
      </div>
    </section>
  );
}

function Line({ line }: { line: NetWorth['line'] }) {
  const [on, setOn] = useState(line.length - 1);
  const low = Math.min(...line.map((p) => p.amountPaise)), high = Math.max(...line.map((p) => p.amountPaise));
  const x = (i: number) => 8 + (i / (line.length - 1)) * 284;
  const y = (paise: number) => (high === low ? 50 : 88 - ((paise - low) / (high - low)) * 76);
  const p = line[on]!;
  return <>
    <svg viewBox="0 0 300 100" className="worth-line" role="img" aria-label={`From ${shortDay(line[0]!.date)} to ${shortDay(line.at(-1)!.date)}`}
      onPointerDown={(e) => pick(e)} onPointerMove={(e) => pick(e)}>
      <polyline points={line.map((q, i) => `${x(i)},${y(q.amountPaise)}`).join(' ')} fill="none" stroke="#6A44D6" strokeWidth="2" strokeLinejoin="round" strokeLinecap="round" />
      <circle cx={x(on)} cy={y(p.amountPaise)} r="5" fill="#6A44D6" stroke="#fff" strokeWidth="2" />
    </svg>
    <div className="between soft" aria-live="polite"><span>{shortDay(p.date)}</span><Amt className="strong dark">{whole(p.amountPaise)}</Amt></div>
  </>;

  function pick(e: React.PointerEvent<SVGSVGElement>) {
    const box = e.currentTarget.getBoundingClientRect();
    setOn(Math.max(0, Math.min(line.length - 1, Math.round(((e.clientX - box.left) / box.width) * (line.length - 1)))));
  }
}
