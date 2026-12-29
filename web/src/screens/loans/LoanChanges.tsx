import { useState } from 'react';
import { Link } from 'react-router';
import { SumLine } from '../../components/SumLine';
import { Amt, BackHeader, Box, Chips, DateBox, Problem, useBack, useSave, Wait } from '../../components/ui';
import { WorthLine } from '../../components/WorthLine';
import { api } from '../../lib/api';
import { usable, useAccounts } from '../../lib/data';
import { fullDay, indiaToday, shortDay } from '../../lib/dates';
import { whole } from '../../lib/invest';
import { months, percent, rate, useAsk, type Early, type Keep, type LoanDetail } from '../../lib/loans';
import { commas, rupees, toInput, toPaise } from '../../lib/money';
import { useThisLoan } from './LoanPage';

const none = 0;
/** 0: he already has the entry, so none is added. */
function usePayer(d: LoanDetail) {
  const accounts = usable(useAccounts().data, d.loan.accountId).filter((a) => a.type !== 'INVESTMENT' && a.type !== 'CARD');
  const [chosen, setChosen] = useState<number>(d.loan.onCard ? accounts[0]?.id ?? none : d.loan.accountId);
  return { account: chosen || null, chips: <section><h2 className="label gap-under">Paid from</h2><Chips label="Paid from" small value={chosen} onChange={setChosen} items={[...accounts, { id: none, name: 'Already in my entries' }]} /></section> };
}

const Over = ({ title }: { title: string }) => <div className="screen"><BackHeader title={title} /><div className="glass empty"><div className="label">This loan is paid off</div></div></div>;

// Pay some of it early

export function PayEarly() {
  const { detail, instead } = useThisLoan('Pay early');
  return !detail ? instead : detail.loan.next ? <EarlyForm key={detail.loan.id} d={detail} /> : <Over title="Pay early" />;
}

function EarlyForm({ d }: { d: LoanDetail }) {
  const { loan: l } = d, emi = l.next!.amountPaise;
  const [every, setEvery] = useState(false);
  const [once, setOnce] = useState(commas(String(Math.max(1, Math.round(Math.min(l.leftPaise / 5, 10_000_000) / 100_000)) * 1000)));
  const [more, setMore] = useState(commas(String(Math.max(1, Math.round(emi / 100_000)) * 100)));
  const [keep, setKeep] = useState<Keep>('EMI');
  const amount = toPaise(every ? more : once) ?? 0;
  const { data: early, error, fresh } = useAsk<Early>(`/loans/${l.id}/early`, amount > 0 ? { amountPaise: amount, everyMonth: every } : null);
  const then = early && (keep === 'MONTHS' && early.smaller ? early.smaller : early.shorter);
  return (
    <div className="screen">
      <BackHeader title="Pay early" />
      <div className="stack">
        <div role="group" aria-label="How" className="chips even">
          <button type="button" className="chip" aria-pressed={!every} onClick={() => setEvery(false)}>One time</button>
          <button type="button" className="chip" aria-pressed={every} onClick={() => { setEvery(true); setKeep('EMI'); }}>Every month</button>
        </div>
        <Box label={every ? 'How much more each month?' : 'How much?'} money value={every ? more : once} onChange={(v) => (every ? setMore : setOnce)(commas(v))} />
        {!every && <Chips label="What gets smaller" small value={keep} onChange={setKeep} items={[{ id: 'EMI', name: 'Finish earlier' }, { id: 'MONTHS', name: 'Smaller EMI' }]} />}
      </div>
      {error ? <Problem text={error.message} /> : !early || !then ? amount > 0 && <Wait error={null} retry={() => {}} /> : <>
        <section className="card" aria-live="polite">
          <h2 className="card-label">{then.savedPaise < 0 ? 'The charge is more than you save, by' : 'You save in interest'}</h2>
          <Amt block className="big mid">{rupees(whole(Math.abs(then.savedPaise)))}</Amt>
          <div className="fd-line">
            <div><div className="card-small">Ends</div><div className="card-value">{shortDay(then.endsOn!)}</div></div>
            <div><div className="card-small">{then.fewer > 0 ? 'Earlier by' : 'New EMI'}</div>{then.fewer > 0 ? <div className="card-value">{months(then.fewer)}</div> : <Amt block className="card-value">{rupees(then.emiPaise)}</Amt>}</div>
          </div>
        </section>
        <section>
          <h2 className="title">Now and then</h2>
          <div className="glass thing mt">
            <Compare now={early.now.left} then={then.left} left={early.leftPaise} after={every ? early.leftPaise : early.leftPaise - amount} />
            <table className="numbers mt">
              <thead><tr><th>With this loan</th><th>Now</th><th>Then</th></tr></thead>
              <tbody>
                <tr><th scope="row">EMI</th><td><Amt>{rupees(early.now.emiPaise)}</Amt></td><td><Amt>{rupees(then.emiPaise)}</Amt></td></tr>
                <tr><th scope="row">EMIs to pay</th><td>{early.now.left.length}</td><td>{then.left.length}</td></tr>
                <tr><th scope="row">Interest to come</th><td><Amt>{rupees(whole(l.interestLeftPaise))}</Amt></td><td><Amt>{rupees(whole(l.interestLeftPaise - then.savedPaise - early.chargePaise))}</Amt></td></tr>
                {early.chargePaise > 0 && <tr><th scope="row">Charge with GST</th><td>None</td><td><Amt>{rupees(whole(early.chargePaise))}</Amt></td></tr>}
              </tbody>
            </table>
          </div>
          {!every && early.smaller && <p className="note">{keep === 'EMI' ? <>With a smaller EMI you save <Amt>{rupees(whole(early.smaller.savedPaise))}</Amt>. </> : <>If you finish earlier you save <Amt>{rupees(whole(early.shorter.savedPaise))}</Amt>. </>}Finishing earlier always saves more.</p>}
          <ChargeNote d={d} />
        </section>
        {every ? <NewEmi d={d} emi={emi + amount} ready={fresh} /> : <Paid key={`${d.closeCharge}`} d={d} amount={amount} keep={keep} charge={early.chargePaise} ready={fresh} />}
      </>}
    </div>
  );
}

/** Two lines of what is left: violet with the extra money, green without. */
function Compare({ now, then, left, after }: { now: number[]; then: number[]; left: number; after: number }) {
  const today = indiaToday(), day = (i: number) => new Date(Date.UTC(Number(today.slice(0, 4)), Number(today.slice(5, 7)) - 1 + i, 1)).toISOString().slice(0, 10);
  const line = [after, ...now.map((_, i) => then[i] ?? 0)];
  return (
    <WorthLine key={then.length} ahead start={then.length} label="What is left, month by month" text={(paise) => rupees(whole(paise))} line={line.map((amountPaise, i) => ({ date: i ? day(i) : today, amountPaise }))} under={[left, ...now]}
      day={(_, i) => (i ? `Left after ${months(i)}` : 'Left today')}>
      {(i) => <p className="bar-key"><span className="k-out" />Then<span className="k-in k-next" />Now <Amt className="strong dark">{rupees(whole(i ? now[i - 1]! : left))}</Amt></p>}
    </WorthLine>
  );
}

const ChargeNote = ({ d }: { d: LoanDetail }) => (
  <p className="note">{d.closeCharge !== null ? `Counted with a charge of ${rate(d.closeCharge)} and 18% GST.`
    : d.loan.floating ? 'RBI: no charge for paying early on a floating-rate loan to a person, given or renewed from 1 January 2026. Ask your bank about an older one.'
      : 'Ask your bank if it takes a charge for paying early.'} {d.closeCharge === null && <Link to="../change" relative="path" className="link-text">Add the charge</Link>}</p>
);

function Paid({ d, amount, keep, charge, ready }: { d: LoanDetail; amount: number; keep: Keep; charge: number; ready: boolean }) {
  const back = useBack();
  const { busy, error, save } = useSave();
  const [date, setDate] = useState(indiaToday());
  const payer = usePayer(d);
  const options: Parameters<typeof save>[2] = { after: () => back(`/plan/loans/${d.loan.id}`) };
  const submit = () => save(async () => {
    const done = await api<{ id: number }>(`/loans/${d.loan.id}/part`, 'POST', { date, amountPaise: amount, chargePaise: charge, keep, accountId: payer.account });
    options.undo = () => api(`/loans/${d.loan.id}/changes/${done.id}`, 'DELETE');
  }, 'Paid early, saved', options);
  return (
    <section className="stack">
      <h2 className="title">Did you pay it?</h2>
      <p className="soft">Pay it in your bank app first and say that it is a part payment. Then note it here.</p>
      <DateBox label="On" value={date} max={indiaToday()} onChange={setDate} />
      {payer.chips}
      <Problem text={error} />
      <button type="button" className="wide" disabled={busy || !ready} onClick={submit}>I paid <Amt>{rupees(amount)}</Amt> early</button>
    </section>
  );
}

function NewEmi({ d, emi, ready }: { d: LoanDetail; emi: number; ready: boolean }) {
  const back = useBack();
  const { busy, error, save } = useSave();
  const options: Parameters<typeof save>[2] = { after: () => back(`/plan/loans/${d.loan.id}`) };
  const submit = () => save(async () => {
    const done = await api<{ id: number }>(`/loans/${d.loan.id}/emi`, 'POST', { emiPaise: emi });
    options.undo = () => api(`/loans/${d.loan.id}/changes/${done.id}`, 'DELETE');
  }, 'New EMI saved', options);
  return (
    <section className="stack">
      <p className="soft">Ask your bank to raise your EMI first. When it says yes, save it here.</p>
      <Problem text={error} />
      <button type="button" className="wide" disabled={busy || !ready} onClick={submit}>My EMI is now <Amt>{rupees(emi)}</Amt></button>
    </section>
  );
}

// Close it

export function CloseLoan() {
  const { detail, instead } = useThisLoan('Close this loan');
  return !detail ? instead : detail.close ? <CloseForm key={detail.loan.id} d={detail} /> : <Over title="Close this loan" />;
}

function CloseForm({ d }: { d: LoanDetail }) {
  const back = useBack();
  const c = d.close!, { busy, error, setError, save } = useSave();
  const [paid, setPaid] = useState(toInput(whole(c.totalPaise)));
  const payer = usePayer(d);
  const options: Parameters<typeof save>[2] = { after: () => back(`/plan/loans/${d.loan.id}`) };
  const submit = () => {
    const paise = toPaise(paid);
    if (!paise || paise < 0) return setError('Type what you paid in all.');
    return save(async () => {
      const done = await api<{ id: number }>(`/loans/${d.loan.id}/close`, 'POST', { amountPaise: paise, chargePaise: c.chargePaise + c.gstPaise, accountId: payer.account });
      options.undo = () => api(`/loans/${d.loan.id}/changes/${done.id}`, 'DELETE');
    }, `${d.loan.name} is closed`, options);
  };
  return (
    <div className="screen">
      <BackHeader title="Close this loan" />
      <section className="card">
        <h2 className="card-label">To pay all of it today</h2>
        <Amt block className={`big ${rupees(whole(c.totalPaise)).length > 8 ? 'long' : 'mid'}`}>{rupees(whole(c.totalPaise))}</Amt>
        <div className="card-line card-part"><span>{c.savesPaise >= 0 ? 'You save in interest' : 'Costs more than going on, by'}</span><Amt>{rupees(whole(Math.abs(c.savesPaise)))}</Amt></div>
      </section>
      <section>
        <h2 className="title">How I get this</h2>
        <div className="glass list mt">
          <SumLine name="Left of the loan" text={`After ${d.loan.paid} EMIs`} amount={rupees(c.leftPaise)} />
          <SumLine name="Interest" text="Since the last EMI, day by day" amount={rupees(c.interestPaise)} />
          {c.chargePaise > 0 && <SumLine name="Closing charge" text={`${rate(d.closeCharge!)} of what is left`} amount={rupees(c.chargePaise)} />}
          {c.gstPaise > 0 && <SumLine name="GST" text="18% of the charge" amount={rupees(c.gstPaise)} />}
        </div>
        {!c.chargeKnown && <ChargeNote d={d} />}
        <p className="note">Your bank app shows the exact amount under foreclosure. That one counts.</p>
      </section>
      <section className="stack">
        <h2 className="title">Did you close it?</h2>
        <Box label="You paid in all" money value={paid} onChange={(v) => { setPaid(v); setError(''); }} />
        {payer.chips}
        <Problem text={error} />
        <button type="button" className="wide" disabled={busy} onClick={submit}>I closed this loan</button>
      </section>
    </div>
  );
}

// The bank changed something

export function BankChange() {
  const { detail, instead } = useThisLoan('The bank changed it');
  return !detail ? instead : detail.loan.next ? <BankForm key={detail.loan.id} d={detail} /> : <Over title="The bank changed it" />;
}

function BankForm({ d }: { d: LoanDetail }) {
  const back = useBack();
  const { busy, error, setError, save } = useSave();
  const [what, setWhat] = useState<'rate' | 'left'>('rate');
  const [newRate, setNewRate] = useState('');
  const [left, setLeft] = useState('');
  const [keep, setKeep] = useState<Keep>('EMI');
  const [date, setDate] = useState(indiaToday());
  const options: Parameters<typeof save>[2] = { after: () => back(`/plan/loans/${d.loan.id}`) };
  const submit = () => {
    const r = percent(newRate), paise = toPaise(left);
    if (what === 'rate' && r === null) return setError('Type a rate from 0 to 60%.');
    if (what === 'left' && (!paise || paise < 0)) return setError('Type what your bank says is left.');
    return save(async () => {
      const done = await api<{ id: number }>(`/loans/${d.loan.id}/${what}`, 'POST', what === 'rate' ? { date, rate: r, keep } : { date, amountPaise: paise });
      options.undo = () => api(`/loans/${d.loan.id}/changes/${done.id}`, 'DELETE');
    }, what === 'rate' ? 'New rate saved' : 'Amount saved', options);
  };
  return (
    <form className="screen" onSubmit={(e) => { e.preventDefault(); void submit(); }}>
      <BackHeader title="The bank changed it" />
      <div role="group" aria-label="What changed" className="chips even">
        <button type="button" className="chip" aria-pressed={what === 'rate'} onClick={() => { setWhat('rate'); setError(''); }}>New rate</button>
        <button type="button" className="chip" aria-pressed={what === 'left'} onClick={() => { setWhat('left'); setError(''); }}>Amount left</button>
      </div>
      <div className="stack">
        {what === 'rate' ? <Box label={`New rate a year, now ${rate(d.loan.rate)}`} number unit="%" value={newRate} onChange={(v) => { setNewRate(v); setError(''); }} />
          : <Box label="Your bank says this is left" money value={left} onChange={(v) => { setLeft(v); setError(''); }} />}
        <DateBox label={what === 'rate' ? 'From' : 'On'} value={date} max={indiaToday()} onChange={setDate} />
      </div>
      {what === 'rate' ? <section>
        <h2 className="label gap-under">What stays the same?</h2>
        <Chips label="What stays the same" small value={keep} onChange={setKeep} items={[{ id: 'EMI', name: 'The EMI' }, { id: 'MONTHS', name: 'The end date' }]} />
        <p className="soft under">{keep === 'EMI' ? 'Most banks do this: the EMI stays, and the loan ends later or earlier.' : `Then it still ends on ${fullDay(d.loan.endsOn)}, with another EMI.`}</p>
      </section> : <p className="soft">I count <Amt>{rupees(d.loan.leftPaise)}</Amt> left today. If your bank says another amount, type it, and I count from there.</p>}
      <Problem text={error} />
      <button type="submit" className="wide" disabled={busy}>{what === 'rate' ? 'Save new rate' : 'Save amount left'}</button>
    </form>
  );
}
