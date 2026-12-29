import { useState, type ReactNode } from 'react';
import { Link, useParams } from 'react-router';
import { Icon } from '../../components/Icon';
import { SumLine } from '../../components/SumLine';
import { Amt, BackHeader, Box, Problem, useBack, useSave, Wait } from '../../components/ui';
import { WorthLine } from '../../components/WorthLine';
import { api } from '../../lib/api';
import { dayName, fullDay, indiaToday, shortDay } from '../../lib/dates';
import { whole } from '../../lib/invest';
import { rate, useLoan, type LoanDetail, type LoanEvent } from '../../lib/loans';
import { rupees, toInput, toPaise } from '../../lib/money';
import { inDays } from '../../lib/plan';

/** The loan of this address, or what to show instead of it. */
export function useThisLoan(title: string) {
  const loan = useLoan(Number(useParams().id));
  return { detail: loan.data, instead: <div className="screen"><BackHeader title={title} /><Wait error={loan.error} retry={() => loan.refetch()} /></div> };
}

export function LoanPage() {
  const { detail, instead } = useThisLoan('Loan');
  return detail ? <Shown key={detail.loan.id} d={detail} /> : instead;
}

function Shown({ d }: { d: LoanDetail }) {
  const { loan: l } = d;
  const left = rupees(whole(l.leftPaise));
  return (
    <div className="screen">
      <BackHeader title={l.name}><Icon name={l.icon} /></BackHeader>
      {l.next ? <section className="card">
        <h2 className="card-label">Left to pay back</h2>
        <Amt block className={`big ${left.length > 8 ? 'long' : 'mid'}`}>{left}</Amt>
        <div className="card-bar"><div style={{ width: `${l.barPercent}%` }} /></div>
        <div className="card-line"><span>{l.paid} of {l.total} EMIs paid</span><span>Ends {shortDay(l.endsOn)}</span></div>
      </section> : <section className="card">
        <h2 className="card-label">Paid off</h2>
        <div className="big long">{shortDay(l.overOn!)}</div>
        <div className="fd-line">
          <div><div className="card-small">You borrowed</div><Amt block className="card-value">{rupees(l.amountPaise)}</Amt></div>
          <div><div className="card-small">Interest you paid</div><Amt block className="card-value">{rupees(whole(d.interestPaidPaise))}</Amt></div>
        </div>
      </section>}
      {l.next && <NextEmi d={d} />}
      {!l.next && <AfterTheLast />}
      {l.next && <section>
        <h2 className="title">What you can do</h2>
        <div className="glass list mt">
          <Do to="early" name="Pay some of it early" text="See how much interest you save" />
          <Do to="close" name="Close this loan" text={<><Amt>{rupees(whole(d.close!.totalPaise))}</Amt> today{d.close!.chargeKnown ? '' : ', plus any charge'}</>} />
          <Do to="bank" name="The bank changed something" text="A new rate, or another amount left" />
        </div>
      </section>}
      {l.next && d.table.length - l.paid > 1 && <section>
        <h2 className="title">Till the end</h2>
        <div className="glass thing mt"><LeftLine d={d} /></div>
      </section>}
      <section>
        <h2 className="title">Interest and EMIs</h2>
        <div className="glass list mt">
          <SumLine name="You borrowed" text={d.feePaise > 0 ? <>And <Amt>{rupees(d.feePaise)}</Amt> fee</> : rateText(d)} amount={rupees(l.amountPaise)} />
          <SumLine name="Interest paid so far" text={d.feePaise > 0 ? rateText(d) : `In ${l.paid} ${l.paid === 1 ? 'EMI' : 'EMIs'}`} amount={rupees(whole(d.interestPaidPaise))} />
          {l.next && <SumLine name="Interest still to come" text="If you just go on" amount={rupees(whole(l.interestLeftPaise))} />}
          <Do to="table" name="All EMIs" text="Every month, every tax year, as a sheet" />
        </div>
      </section>
      <Happened d={d} />
      <End d={d} />
    </div>
  );
}

const rateText = (d: LoanDetail) => `${rate(d.loan.rate)} a year${d.loan.floating ? ', can change' : ''}`;

const Do = ({ to, name, text }: { to: string; name: string; text: ReactNode }) => (
  <Link to={to}><span className="cut"><span className="block label cut">{name}</span><span className="block soft cut">{text}</span></span><Icon name="line-chevron" /></Link>
);

/** He confirms every EMI. One tap when the amount is right, or when his bank had already reported it. */
function NextEmi({ d }: { d: LoanDetail }) {
  const { loan: l } = d, n = l.next!, found = n.maybePaid, today = indiaToday();
  const { busy, error, setError, save } = useSave();
  const [other, setOther] = useState<string | null>(null);
  const pay = (more: { txnId?: number; amountPaise?: number } = {}) => save(() => api(`/loans/${l.id}/paid`, 'POST', { number: n.number, ...more }), n.number === l.total ? `${l.name} is paid off` : `EMI ${n.number} is paid`,
    { undo: () => api(`/loans/${l.id}/undo`, 'POST'), after: () => setOther(null) });
  const payOther = () => { const paise = toPaise(other ?? ''); return !paise || paise < 0 ? setError('Type an amount above ₹0.') : pay({ amountPaise: paise }); };
  return (
    <section>
      <h2 className="title">Next EMI</h2>
      <div className="glass thing mt"><div className="stack">
        <div className="row">
          <span className="cut"><span className="block label">EMI {n.number} of {l.total}</span><span className={`block soft${n.inDays < 0 ? ' loss' : ''}`}>{dayName(n.due, today)}{n.due === today ? '' : `, ${inDays(n.inDays)}`}</span></span>
          <Amt className="list-amount">{rupees(n.amountPaise)}</Amt>
        </div>
        <p className="soft"><Amt>{rupees(n.amountPaise - whole(n.interestPaise))}</Amt> pays back the loan, <Amt>{rupees(whole(n.interestPaise))}</Amt> is interest.</p>
        {n.late > 1 && <p className="soft loss">{n.late} EMIs are past their day. Confirm the oldest first.</p>}
        {n.missingPaise !== null && <p className="soft loss">{l.account} is <Amt>{rupees(n.missingPaise)}</Amt> short for it. Banks take a fee when an EMI fails.</p>}
        {found && <p className="soft">You have <strong>{found.name}</strong>, <Amt>{rupees(Math.abs(found.amountPaise))}</Amt>, on {dayName(found.date, today)}. Is that this one?</p>}
        {other !== null && <Box label="How much did you pay?" money value={other} onChange={(v) => { setOther(v); setError(''); }} />}
        <Problem text={error} />
        <div className="chips">
          {other !== null ? <button type="button" className="chip small on" disabled={busy} onClick={payOther}>I paid this</button> : <>
            {found && <button type="button" className="chip small on" disabled={busy} onClick={() => pay({ txnId: found.id })}>Yes, that is it</button>}
            <button type="button" className={`chip small${found ? '' : ' on'}`} disabled={busy} onClick={() => pay()}>{found ? 'No, add it' : 'I paid it'}</button>
          </>}
          <button type="button" className="link" onClick={() => setOther(other === null ? toInput(n.amountPaise) : null)}>{other === null ? 'Other amount' : 'Cancel'}</button>
        </div>
      </div></div>
    </section>
  );
}

function LeftLine({ d }: { d: LoanDetail }) {
  const { loan: l } = d, today = indiaToday(), open = d.table.slice(l.paid);
  return (
    <WorthLine ahead start={0} label="What is left after each EMI" text={(paise) => rupees(whole(paise))} line={[{ date: today, amountPaise: l.leftPaise }, ...open.map((m) => ({ date: m.due, amountPaise: m.left }))]}
      day={(date, i) => (i ? `Left after EMI ${open[i - 1]!.number}, ${fullDay(date)}` : 'Left today')}>
      {(i) => <p className="soft">{i ? <>Of that EMI <Amt className="strong dark">{rupees(open[i - 1]!.pay - whole(open[i - 1]!.interest))}</Amt> pays back, <Amt className="strong dark">{rupees(whole(open[i - 1]!.interest))}</Amt> is interest.</> : 'Slide to see how it gets less.'}</p>}
    </WorthLine>
  );
}

const WORDS: Record<LoanEvent['kind'], (e: LoanEvent) => ReactNode> = {
  PART: () => 'Paid early',
  RATE: (e) => `New rate, ${rate(e.rate!)}`,
  EMI: () => 'New EMI',
  LEFT: () => 'Left, as your bank says',
  CLOSE: () => 'Closed',
};

/** What he did with this loan, the newest first. The last EMI and every change can be taken back. */
function Happened({ d }: { d: LoanDetail }) {
  const { busy, error, save } = useSave();
  const [all, setAll] = useState(false);
  if (!d.payments.length && !d.events.length) return null;
  const { loan: l } = d, today = indiaToday(), closed = d.events.some((e) => e.kind === 'CLOSE');
  const back = (work: () => Promise<unknown>) => <button type="button" className="link" disabled={busy} onClick={() => save(work, 'Taken back')}>Take back</button>;
  const paid = all ? d.payments : d.payments.slice(0, 3);
  return (
    <section>
      <h2 className="title">What you did</h2>
      <Problem text={error} />
      <div className="glass list mt">
        {d.events.map((e) => (
          <div key={e.id} className="fold">
            <SumLine name={WORDS[e.kind](e)} text={<>{dayName(e.date, today)}{e.kind === 'PART' && e.savedPaise > 0 && <>, saves <Amt>{rupees(whole(e.savedPaise))}</Amt></>}{e.kind === 'PART' && e.fewer > 0 && ` and ${e.fewer} ${e.fewer === 1 ? 'EMI' : 'EMIs'}`}</>} amount={e.kind === 'RATE' ? '' : rupees(e.amountPaise)} />
            {back(() => api(`/loans/${l.id}/changes/${e.id}`, 'DELETE'))}
          </div>
        ))}
        {paid.map((p, i) => (
          <div key={p.number} className="fold">
            <SumLine name={`EMI ${p.number}`} text={`Paid on ${dayName(p.paidOn, today)}`} amount={rupees(p.amountPaise)} />
            {i === 0 && !closed && back(() => api(`/loans/${l.id}/undo`, 'POST'))}
          </div>
        ))}
        {d.payments.length > 3 && <button type="button" className="link" aria-expanded={all} onClick={() => setAll(!all)}>{all ? 'Show less' : `Show all ${d.payments.length} EMIs`}</button>}
      </div>
    </section>
  );
}

/** What banks give back, and what goes wrong when nobody asks for it. */
export const AfterTheLast = () => (
  <section>
    <h2 className="title">Now get these</h2>
    <div className="glass list mt">
      {([['The closing letter', 'Banks call it NOC or no dues certificate'], ['Your papers back', 'Home papers, bike or car papers, gold, cheques'], ['A clean credit report', 'Look after a month or two: it must say closed'], ['The auto-debit off', 'So no EMI leaves your bank by mistake']] as const).map(([name, text]) => (
        <div key={name}><span><span className="block label">{name}</span><span className="block soft">{text}</span></span></div>
      ))}
    </div>
  </section>
);

function End({ d }: { d: LoanDetail }) {
  const back = useBack();
  const { busy, error, save } = useSave();
  const { loan: l } = d;
  return <>
    <Problem text={error} />
    <div className="links">
      <Link className="link row" to="change">Change</Link>
      <button type="button" className="link danger" disabled={busy} onClick={() => save(() => api(`/loans/${l.id}`, 'DELETE'), 'Loan removed', { gone: ['loans', l.id], after: () => back('/plan/loans'), undo: () => api(`/loans/${l.id}/restore`, 'POST') })}>Remove this loan</button>
    </div>
  </>;
}
