import { useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router';
import { Amt, BackHeader, Box, Chips, DateBox, Problem, Switch, useBack, useSave, Wait } from '../../components/ui';
import { api, type Account } from '../../lib/api';
import { usable, useAccounts } from '../../lib/data';
import { addDays, indiaToday, shortDay } from '../../lib/dates';
import { whole } from '../../lib/invest';
import { KINDS, months as inMonths, paidSoFar, percent, rate as asRate, useAsk, type LoanDetail, type LoanKind, type LoanSum } from '../../lib/loans';
import { rupees, toInput, toPaise } from '../../lib/money';
import { useBills } from '../../lib/plan';
import { useThisLoan } from './LoanPage';

export function NewLoan() {
  const accounts = useAccounts();
  if (!accounts.data) return <div className="screen"><BackHeader title="Add a loan" /><Wait error={accounts.error} retry={() => accounts.refetch()} /></div>;
  return <LoanForm accounts={accounts.data} />;
}

export function ChangeLoan() {
  const { detail, instead } = useThisLoan('Change loan');
  const accounts = useAccounts();
  return detail && accounts.data ? <LoanForm key={detail.loan.id} accounts={accounts.data} d={detail} /> : instead;
}

const count = (text: string) => (/^\d{1,3}$/.test(text) ? Number(text) : -1);

function LoanForm({ accounts, d }: { accounts: Account[]; d?: LoanDetail }) {
  const back = useBack(), navigate = useNavigate();
  const asked = useSearchParams()[0], from = (name: string) => asked.get(name) ?? '';
  const today = indiaToday(), l = d?.loan;
  const { busy, error, setError, save } = useSave();
  const [name, setName] = useState(l?.name ?? '');
  const [kind, setKind] = useState<LoanKind>(l?.kind ?? 'PRODUCT');
  const [amount, setAmount] = useState(l ? toInput(l.amountPaise) : from('amount'));
  const [months, setMonths] = useState(d ? String(d.months) : from('months'));
  const [emi, setEmi] = useState(d ? toInput(d.emiPaise) : from('emi'));
  const [rate, setRate] = useState(d ? String(d.table[0]?.rate ?? l!.rate) : from('rate'));
  const [first, setFirst] = useState(d?.firstDue ?? addDays(today, 30));
  const [typedPaid, setPaid] = useState<string | null>(d ? String(d.paidBefore) : null);
  const payers = usable(accounts, l?.accountId).filter((a) => a.type !== 'INVESTMENT'), banks = payers.filter((a) => a.type !== 'CARD');
  const [account, setAccount] = useState(l?.accountId ?? banks[0]?.id ?? payers[0]?.id ?? null);
  const [came, setCame] = useState(false);
  const [cameTo, setCameTo] = useState(banks[0]?.id ?? null);
  const [cameAmount, setCameAmount] = useState('');
  const [more, setMore] = useState(!!d && (d.feePaise > 0 || d.closeCharge !== null || l!.floating));
  const [fee, setFee] = useState(d?.feePaise ? toInput(d.feePaise) : '');
  const [charge, setCharge] = useState(d?.closeCharge != null ? String(d.closeCharge) : '');
  const [floating, setFloating] = useState(l?.floating ?? false);
  const [remind, setRemind] = useState(d?.remindDays ?? 3);
  const [dropBill, setDropBill] = useState(true);

  const paid = typedPaid ?? String(paidSoFar(first, today)), before = count(paid);
  const amountPaise = toPaise(amount) ?? 0, emiPaise = emi.trim() ? toPaise(emi) : null, r = rate.trim() ? percent(rate) : null, n = count(months);
  const wrongRate = !!rate.trim() && r === null, ready = amountPaise > 0 && n >= 1 && n <= 480 && !wrongRate && (r !== null || (emiPaise ?? 0) > 0) && !!first;
  const ask = ready ? { amountPaise, months: n, rate: r, emiPaise: emiPaise && emiPaise > 0 ? emiPaise : null, firstDue: first } : null;
  const { data: sum, error: noSum } = useAsk<LoanSum>('/loans/sum', ask);
  const canCome = !d && before === 0 && !['PRODUCT', 'CARD'].includes(kind), feePaise = toPaise(fee || '0');
  const cameText = cameAmount || (amountPaise > 0 ? toInput(Math.max(0, amountPaise - (feePaise ?? 0))) : '');
  const bill = useBills().data?.find((b) => !d && !b.moneyIn && b.repeats === 'MONTHLY' && sum && Math.abs(b.amountPaise - sum.emiPaise) <= 100);
  const type = (set: (v: string) => void) => (v: string) => { set(v); setError(''); };

  const submit = () => {
    const closeCharge = charge.trim() ? percent(charge, 20) : null, camePaise = toPaise(cameText);
    if (!name.trim()) return setError('Give the loan a name.');
    if (amountPaise <= 0) return setError('Type how much you borrowed.');
    if (n < 1 || n > 480) return setError('Type how many months, from 1 to 480.');
    if (wrongRate) return setError('Type a rate from 0 to 60%.');
    if (!ask) return setError('Type the EMI or the rate. I work out the other one.');
    if (before < 0) return setError('Type how many EMIs you paid already, or 0.');
    if (feePaise === null || feePaise < 0) return setError('Type the fee, or leave it empty.');
    if (charge.trim() && closeCharge === null) return setError('Type a charge from 0 to 20%, or leave it empty.');
    if (canCome && came && (!camePaise || camePaise < 0)) return setError('Type how much came to your bank.');
    const made = { id: l?.id ?? 0 };
    return save(async () => {
      const s = await api<LoanSum>('/loans/sum', 'POST', ask);
      const body = {
        name, kind, amountPaise, months: n, rate: s.rate, emiPaise: s.emiPaise, firstDue: first, paidBefore: before, accountId: account, feePaise, closeCharge, floating, remindDays: remind,
        money: canCome && came ? { accountId: cameTo, amountPaise: camePaise } : null,
      };
      if (d) return api(`/loans/${made.id}`, 'PUT', body);
      made.id = (await api<{ id: number }>('/loans', 'POST', body)).id;
      if (bill && dropBill) await api(`/bills/${bill.id}`, 'DELETE');
    }, d ? 'Loan saved' : `${name.trim()} added`, { after: () => (d ? back(`/plan/loans/${made.id}`) : navigate(`/plan/loans/${made.id}`, { replace: true })) });
  };

  return (
    <form className="screen" onSubmit={(e) => { e.preventDefault(); void submit(); }}>
      <BackHeader title={d ? 'Change loan' : 'Add a loan'} />
      <section className="stack">
        <Chips label="Kind" small items={KINDS} value={kind} onChange={(k) => { setKind(k); const card = payers.find((a) => a.type === 'CARD'); if (k === 'CARD' && card) setAccount(card.id); }} />
        <Box label="Name" value={name} onChange={type(setName)} maxLength={40} placeholder="Phone EMI, bike loan" />
        <div className="halves"><Box label="You borrowed" money value={amount} onChange={type(setAmount)} /><Box label="For" number unit="months" value={months} onChange={type((v) => setMonths(v.replace(/\D/g, '').slice(0, 3)))} /></div>
        <div className="halves"><Box label="EMI each month" money value={emi} onChange={type(setEmi)} placeholder={!emi && sum ? toInput(sum.emiPaise) : ''} /><Box label="Rate a year" number unit="%" value={rate} onChange={type((v) => setRate(v.slice(0, 6)))} placeholder={!rate && sum ? String(sum.rate) : ''} /></div>
        <p className="soft">Type the EMI or the rate, the one you know. I work out the other. No interest? Type 0%.</p>
        <DateBox label="First EMI" value={first} onChange={setFirst} />
        <Box label="EMIs you paid already" number value={paid} onChange={type((v) => setPaid(v.replace(/\D/g, '').slice(0, 3)))} />
      </section>
      {noSum ? <Problem text={noSum.message} /> : sum && <section className="card" aria-live="polite">
        <h2 className="card-label">{emiPaise ? `Really ${asRate(sum.rate)} a year` : 'Your EMI'}</h2>
        <Amt block className={`big ${rupees(sum.emiPaise).length > 8 ? 'long' : 'mid'}`}>{rupees(sum.emiPaise)}</Amt>
        <div className="fd-line">
          <div><div className="card-small">Interest in all</div><Amt block className="card-value">{rupees(whole(sum.interestPaise))}</Amt></div>
          <div><div className="card-small">Ends</div><div className="card-value">{shortDay(sum.endsOn)}</div></div>
        </div>
      </section>}
      {sum && ask && sum.months !== n && <p className="soft loss">With these numbers it takes {inMonths(sum.months)}, not {inMonths(n)}. Check the EMI, the rate and the months.</p>}
      <section><h2 className="label gap-under">The EMI leaves from</h2><Chips label="The EMI leaves from" small items={payers} value={account} onChange={setAccount} /></section>
      {canCome && <section className="stack">
        <Switch on={came} onChange={setCame} title="The money came to my bank" detail="I add it to your balance. It is not income." />
        {came && <><Box label="How much came" money value={cameText} onChange={type(setCameAmount)} /><Chips label="It came to" small items={banks} value={cameTo} onChange={setCameTo} /></>}
      </section>}
      {bill && <Switch on={dropBill} onChange={setDropBill} title={`Remove the bill "${bill.name}"`} detail="It has the same amount, so it would count twice." />}
      <section className="stack">
        <div className="links"><button type="button" className="link" aria-expanded={more} onClick={() => setMore(!more)}>{more ? 'Hide the rest' : 'Fee, charges and reminder'}</button></div>
        {more && <>
          <div className="halves"><Box label="Fee with GST" money value={fee} onChange={type(setFee)} placeholder="0" /><Box label="Charge to close early" number unit="%" value={charge} onChange={type((v) => setCharge(v.slice(0, 5)))} /></div>
          <p className="soft">Both are in your loan papers. Leave the charge empty when you do not know it.</p>
          <Switch on={floating} onChange={setFloating} title="Floating rate" detail="The bank can change the rate, as in most home loans" />
          <div><h2 className="label gap-under">Remind me</h2><Chips label="Remind me" small value={remind} onChange={setRemind} items={[{ id: 0, name: 'On the day' }, { id: 1, name: '1 day before' }, { id: 3, name: '3 days before' }, { id: 7, name: '7 days before' }]} /></div>
        </>}
      </section>
      {!!d?.events.length && <p className="soft">These are the numbers from when the loan began. What changed later stays as you saved it.</p>}
      <Problem text={error} />
      <button type="submit" className="wide" disabled={busy}>Save loan</button>
    </form>
  );
}
