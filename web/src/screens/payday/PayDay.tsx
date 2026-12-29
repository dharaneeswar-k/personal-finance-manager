import { useState } from 'react';
import { Link } from 'react-router';
import { Icon } from '../../components/Icon';
import { RowList } from '../../components/RowList';
import { SumLine } from '../../components/SumLine';
import { Tick } from '../../components/Tick';
import { Amt, BottomBar, Box, Problem, Switch, useSave, Wait } from '../../components/ui';
import { api } from '../../lib/api';
import { dayMonth, dayShort } from '../../lib/dates';
import { rupees, signed, toInput, toPaise } from '../../lib/money';
import { isHis, mustPay, startMonth, undoMonth, usePayDay, type MonthPart, type PayDay as Data, type PayMonth, type SplitPlan } from '../../lib/payday';
import { inDays } from '../../lib/plan';
import { POT } from '../../lib/pot';
import { groups, PlanRows, SplitBar } from './pieces';

export const cardSize = (text: string) => `big ${text.length > 8 ? 'long' : 'mid'}`;

/** One salary: split it on the day it comes, then live from what each day gets. */
export function PayDay() {
  const pay = usePayDay();
  return (
    <div className="screen">
      <h1 className="title">Pay day</h1>
      {!pay.data ? <Wait error={pay.error} retry={() => pay.refetch()} />
        : pay.data.state === 'NO_SALARY' ? <NoSalary d={pay.data} />
        : pay.data.state === 'RUNNING' ? <Running m={pay.data.month!} />
        : <Split key={pay.data.state} d={pay.data} plan={pay.data.plan!} />}
      {pay.data?.last && <section><h2 className="title">Before this</h2><RowList rows={[{ to: '/payday/past', icon: 'calculator', name: 'How my months went', text: `The last one ended on ${dayMonth(pay.data.last.until)}` }]} /></section>}
      <BottomBar current="/payday" />
    </div>
  );
}

function NoSalary({ d }: { d: Data }) {
  return (
    <>
      <div className="glass empty">
        <div className="label">Tell me your salary first</div>
        <p className="soft">Then, on the day it comes, I split it: what you must pay, what you save, and how much you can spend each day.</p>
        <Link to="/plan/bills/new?salary=1" className="wide mt">Add my salary</Link>
      </div>
      {d.balancePaise > 0 && <section><h2 className="title">Or start today</h2><RowList rows={[{ to: '/payday/now', icon: 'cash', name: 'Use the money I have now', text: 'Shared by the days of one month' }]} /></section>}
    </>
  );
}

/** Before the salary, and on the day it comes. */
function Split({ d, plan }: { d: Data; plan: SplitPlan }) {
  const { busy, error, setError, save } = useSave();
  const came = d.came;
  const [nextDays, setNextDays] = useState(d.nextDays);
  const [typing, setTyping] = useState(false);
  const [amount, setAmount] = useState(toInput(d.salary?.amountPaise ?? 0));
  const start = () => {
    const paise = came ? came.amountPaise : toPaise(amount);
    if (!paise || paise < 0) return setError('Type how much came.');
    return save(() => startMonth(came ? { source: 'ENTRY', txnId: came.txnId, amountPaise: paise, nextDays } : { source: 'TYPED', amountPaise: paise, nextDays }), 'Your month has started', { undo: undoMonth });
  };
  const late = !came && d.salary!.inDays < 0;
  return (
    <>
      <section className="card">
        <h2 className="card-label">{came ? 'Your salary came' : late ? 'Your salary is late' : d.salary!.inDays === 0 ? 'Your salary comes today' : `Your salary comes ${inDays(d.salary!.inDays)}`}</h2>
        <Amt block className={cardSize(rupees(plan.salaryPaise))}>{rupees(plan.salaryPaise)}</Amt>
        <SplitBar amounts={groups(plan)} />
      </section>
      <section>
        <h2 className="title">{came ? 'I split it like this' : 'I will split it like this'}</h2>
        <PlanRows plan={plan} />
        <p className="note">For {plan.days} days, until {dayMonth(plan.until)}, the day before your next salary.</p>
      </section>
      <div className="stack">
        {(came || typing) && <Switch on={nextDays} onChange={setNextDays} title="Keep unused money for the next days" detail={nextDays ? 'Spend less today, and tomorrow gets more' : `Off: what you do not spend goes into the ${POT}`} />}
        {typing && !came && <Box label="How much came?" money value={amount} onChange={(v) => { setAmount(v); setError(''); }} />}
        {plan.tooMuchPaise > 0 && <p className="error">The parts are <Amt>{rupees(plan.tooMuchPaise)}</Amt> more than your salary. Change the split first.</p>}
        <Problem text={error} />
        {came || typing ? <button type="button" className="wide" disabled={busy || plan.tooMuchPaise > 0} onClick={start}>Start this month</button>
          : <button type="button" className="wide" onClick={() => setTyping(true)}>My salary came</button>}
        <div className="links centre">
          <Link to="/payday/split" className="link row">Change the split</Link>
          {!came && <Link to="/payday/now" className="link row">Start with what I have</Link>}
        </div>
      </div>
    </>
  );
}

/** One line for each thing to pay, with weekly ones once for each week. */
const payLink = (p: MonthPart) => (p.kind === 'EMI' ? `/plan/loans/${p.ref}` : p.kind === 'CARD' ? `/plan/cards/${p.ref}#pay` : p.kind === 'SIP' ? `/investments/${p.ref}` : `/plan/bills?open=${p.ref}`);

function Running({ m }: { m: PayMonth }) {
  const { busy, error, save } = useSave();
  const [open, setOpen] = useState(false);
  const his = m.parts.filter((p) => isHis(p.kind)), must = m.parts.filter((p) => mustPay(p.kind)), sips = m.parts.filter((p) => p.kind === 'SIP');
  const toMove = his.filter((p) => !p.done);
  const sum = (list: MonthPart[]) => list.reduce((s, p) => s + p.amountPaise, 0);
  const left = Math.max(0, m.leftPaise - m.spentTodayPaise);
  const tick = (p: MonthPart) => save(() => api(`/payday/parts/${p.id}/done`, p.done ? 'DELETE' : 'POST'), p.done ? `${p.name} is open again` : `${p.name} is done`, { undo: () => api(`/payday/parts/${p.id}/done`, p.done ? 'POST' : 'DELETE') });
  const again = (nextDays?: boolean) => save(() => api('/payday/again', 'POST', { nextDays }), nextDays === undefined ? 'Your days are planned again' : 'Saved');
  const unpaid = [...must, ...sips].filter((p) => !p.done);
  return (
    <>
      <section className="card">
        <h2 className="card-label">You can spend each day</h2>
        <Amt block className={cardSize(rupees(m.limitPaise))}>{rupees(m.limitPaise)}</Amt>
        <div className="card-bar" role="img" aria-label={`Day ${m.day} of ${m.days}`}><div style={{ width: `${Math.round((m.day / m.days) * 100)}%` }} /></div>
        <div className="card-line"><span><Amt>{rupees(left)}</Amt> left</span><span>{m.daysLeft === 1 ? 'Last day' : `${m.daysLeft} days to go`}</span></div>
      </section>

      {m.fresh.length > 0 && <section>
        <h2 className="title">New to pay</h2>
        <div className="glass list mt">{m.fresh.map((p) => <Link key={p.kind + p.ref + p.due} to={payLink(p)} className="pic-row"><Icon name={p.icon} /><span className="grow"><span className="block label cut">{p.name}</span><span className="block soft">{dayShort(p.due!)}, not in your plan</span></span><Amt className="list-amount">{rupees(p.amountPaise)}</Amt><Icon name="line-chevron" /></Link>)}</div>
        <button type="button" className="chip mt" disabled={busy} onClick={() => again()}>Plan the days left again</button>
      </section>}
      {!m.fresh.length && !m.nextDays && m.safePaise < m.limitPaise && <div className="glass empty">
        <div className="label">You spent more than planned</div>
        <p className="soft"><Amt>{rupees(m.leftPaise)}</Amt> is left for {m.daysLeft} {m.daysLeft === 1 ? 'day' : 'days'}. With <Amt>{rupees(m.safePaise)}</Amt> a day it is enough.</p>
        <button type="button" className="chip on mt" disabled={busy} onClick={() => again()}>Use {rupees(m.safePaise)} a day</button>
      </div>}
      <Problem text={error} />

      {m.lastDays && <div className="glass empty">
        <div className="label">{m.daysLeft === 1 ? 'The last day' : `The last ${m.daysLeft} days`}</div>
        <p className="soft">{unpaid.length ? <>Still to pay before your salary: <Amt>{rupees(sum(unpaid))}</Amt> for {[...new Set(unpaid.map((p) => p.name))].join(', ')}. </> : 'Everything is paid. '}{toMove.length ? <>Not put aside yet: <Amt>{rupees(sum(toMove))}</Amt>. </> : ''}<Amt>{rupees(m.safePaise)}</Amt> a day takes you to {dayMonth(m.until)}.</p>
      </div>}

      {toMove.length > 0 && <section>
        <h2 className="title">Put aside first</h2>
        <div className="glass list mt">{toMove.map((p) => <Pick key={p.id} part={p} busy={busy} onTick={() => tick(p)} />)}</div>
        <p className="note">Move it in your bank app, then tick it here. I cannot move money.</p>
      </section>}

      <section>
        <h2 className="title">This salary</h2>
        <div className="glass list mt">
          {must.length > 0 && <Group icon="bills" name="Must pay" parts={must} sum={sum} open={open} flip={() => setOpen(!open)} />}
          {sips.length > 0 && <Link to="/investments/sips" className="pic-row"><Icon name="sip" /><span className="grow"><span className="block label">Monthly SIPs</span><span className="block soft">{sips.every((p) => p.done) ? 'Their days have passed' : `Next on ${dayMonth(sips.find((p) => !p.done)!.due!)}`}</span></span><Amt className="list-amount">{rupees(sum(sips))}</Amt></Link>}
          {his.filter((p) => p.done).map((p) => <Pick key={p.id} part={p} busy={busy} onTick={() => tick(p)} />)}
          <div className="pic-row"><Icon name="food" /><span className="grow"><span className="block label">Daily spending</span><span className="block soft"><Amt>{rupees(m.spentPaise + m.spentTodayPaise)}</Amt> spent in {m.day} {m.day === 1 ? 'day' : 'days'}</span></span><Amt className="list-amount">{rupees(m.poolPaise)}</Amt></div>
        </div>
      </section>

      <Sum m={m} parts={sum(m.parts)} />

      <div className="stack">
        <Switch on={m.nextDays} disabled={busy} onChange={(on) => void again(on)} title="Keep unused money for the next days" detail={m.nextDays ? 'Spend less today, and tomorrow gets more' : `Off: what you do not spend goes into the ${POT}`} />
        <div className="links centre">
          <Link to="/payday/split" className="link row">Change the split</Link>
          <button type="button" className="link danger" disabled={busy} onClick={() => save(() => api('/payday/stop', 'POST'), 'The plan has stopped')}>Stop this plan</button>
        </div>
      </div>
    </>
  );
}

const Pick = ({ part: p, busy, onTick }: { part: MonthPart; busy: boolean; onTick: () => void }) => (
  <button type="button" role="checkbox" aria-checked={p.done} disabled={busy} className="pic-row" onClick={onTick}>
    <Icon name={p.icon} /><span className="grow"><span className="block label cut">{p.name}</span><span className="block soft">{p.done ? 'Done' : 'Tap when it is done'}</span></span><Amt className="list-amount">{rupees(p.amountPaise)}</Amt><Tick on={p.done} />
  </button>
);

function Group({ icon, name, parts, sum, open, flip }: { icon: string; name: string; parts: MonthPart[]; sum: (p: MonthPart[]) => number; open: boolean; flip: () => void }) {
  const paid = sum(parts.filter((p) => p.done));
  return (
    <div className="fold">
      <button type="button" className="pic-row" aria-expanded={open} onClick={flip}><Icon name={icon} /><span className="grow"><span className="block label">{name}</span><span className="block soft">{paid === sum(parts) ? 'All paid' : paid ? <><Amt>{rupees(paid)}</Amt> paid</> : 'Nothing paid yet'}</span></span><Amt className="list-amount">{rupees(sum(parts))}</Amt></button>
      {open && <div className="fold-in stack">{parts.map((p) => <Link key={p.id} to={payLink(p)}><SumLine name={p.name} text={p.done ? 'Paid' : p.due ? dayShort(p.due) : undefined} amount={rupees(p.amountPaise)} /></Link>)}</div>}
    </div>
  );
}

/** Every part of the daily amount. The first rows add up to the money for spending, the next ones to what is left. */
function Sum({ m, parts }: { m: PayMonth; parts: number }) {
  const [open, setOpen] = useState(false);
  return (
    <section>
      <button type="button" className="link" aria-expanded={open} onClick={() => setOpen(!open)}>{open ? 'Hide the sum' : 'How I get this'}</button>
      {open && <div className="glass list mt">
        <SumLine name="Salary" text={dayMonth(m.from)} amount={rupees(m.salaryPaise)} />
        {m.gonePaise > 0 && <SumLine name="Gone before you started" amount={rupees(-m.gonePaise)} />}
        {parts > 0 && <SumLine name="Must pay and put aside" amount={rupees(-parts)} />}
        <SumLine name="For daily spending" text={`${m.days} days`} amount={rupees(m.poolPaise)} />
        {m.spentPaise > 0 && <SumLine name="Spent till yesterday" amount={rupees(-m.spentPaise)} />}
        {m.intoPotPaise !== 0 && <SumLine name={m.intoPotPaise > 0 ? `Went into the ${POT}` : `Came from the ${POT}`} amount={signed(-m.intoPotPaise)} />}
        <SumLine name="Left for today and after" text={`${m.daysLeft} ${m.daysLeft === 1 ? 'day' : 'days'}`} amount={rupees(m.leftPaise)} />
        <SumLine name="Safe for each day" text="In whole rupees, down" amount={rupees(m.safePaise)} />
      </div>}
    </section>
  );
}
