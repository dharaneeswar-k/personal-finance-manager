import { useEffect, useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router';
import { Icon } from '../../components/Icon';
import { Amt, BackHeader, Box, CategoryStrip, Chips, DateBox, Problem, useBack, useSave, Wait } from '../../components/ui';
import { api } from '../../lib/api';
import { usable, useAccounts, useCategories } from '../../lib/data';
import { dayName, indiaToday } from '../../lib/dates';
import { rupees, toInput, toPaise } from '../../lib/money';
import { useDues } from '../../lib/dues';
import { inDays, REPEATS, useBills, type Bill, type Repeat } from '../../lib/plan';

export function Bills() {
  const bills = useBills();
  const dues = useDues();
  const { busy, error, save } = useSave();
  const wanted = Number(useSearchParams()[0].get('open')) || null;
  const [open, setOpen] = useState(wanted);
  const ready = !!bills.data;
  useEffect(() => { if (ready && wanted) document.getElementById(`bill-${wanted}`)?.scrollIntoView({ block: 'center' }); }, [ready, wanted]);
  if (!bills.data) return <div className="screen"><BackHeader title="Bills" /><Wait error={bills.error} retry={() => bills.refetch()} /></div>;
  const today = indiaToday();
  const month = (dues.data?.items ?? []).filter((d) => d.kind === 'BILL').reduce((s, d) => s + d.amountPaise, 0);
  const undo = (b: Bill) => () => api(`/bills/${b.id}/undo`, 'POST');
  const pay = (b: Bill, txnId?: number) => save(() => api(`/bills/${b.id}/paid`, 'POST', { due: b.nextDue, txnId }), b.moneyIn ? `${b.name} added` : `${b.name} marked as paid`, { undo: undo(b), after: () => setOpen(null) });
  return (
    <div className="screen">
      <BackHeader title="Bills"><Link to="/plan/bills/new" className="glass round" aria-label="Add a bill"><Icon name="line-plus" /></Link></BackHeader>
      {month > 0 && <section className="card"><h2 className="card-label">To pay in the next 30 days</h2><Amt block className={`big ${rupees(month).length > 8 ? 'long' : 'mid'}`}>{rupees(month)}</Amt></section>}
      <Problem text={error} />
      {bills.data.length ? (
        <div className="glass list">
          {bills.data.map((b) => (
            <div key={b.id} id={`bill-${b.id}`} className="fold">
              <button type="button" className="pic-row" aria-expanded={open === b.id} onClick={() => setOpen(open === b.id ? null : b.id)}>
                <Icon name={b.icon} />
                <span className="grow"><span className="block label cut">{b.name}</span><span className={`block soft${b.inDays < 0 ? ' loss' : ''}`}>{b.inDays === 0 ? 'Due today' : `${dayName(b.nextDue, today)}, ${inDays(b.inDays)}`}</span></span>
                <Amt className={`list-amount${b.moneyIn ? ' in' : ''}`}>{b.moneyIn ? '+' : ''}{rupees(b.amountPaise)}</Amt>
              </button>
              {(open === b.id || b.inDays <= 0) && (
                <div className="stack fold-in">
                  {b.maybePaid && <p className="soft">You have <strong>{b.maybePaid.name}</strong>, <Amt>{rupees(Math.abs(b.maybePaid.amountPaise))}</Amt>, on {dayName(b.maybePaid.date, today)}. Is that this one?</p>}
                  <div className="chips">
                    {b.maybePaid && <button type="button" className="chip small on" disabled={busy} onClick={() => pay(b, b.maybePaid!.id)}>Yes, that is it</button>}
                    <button type="button" className={`chip small${b.maybePaid ? '' : ' on'}`} disabled={busy} onClick={() => pay(b)}>{b.maybePaid ? 'No, add it' : b.moneyIn ? 'It arrived' : 'I paid it'}</button>
                  </div>
                  <div className="links">
                    <button type="button" className="link" disabled={busy} onClick={() => save(() => api(`/bills/${b.id}/skip`, 'POST', { due: b.nextDue }), 'Skipped this time', { undo: undo(b), after: () => setOpen(null) })}>Skip this time</button>
                    <Link className="link row" to={`/plan/bills/${b.id}`}>Change</Link>
                  </div>
                </div>
              )}
            </div>
          ))}
        </div>
      ) : <div className="glass empty"><div className="label">No bills yet</div><p className="soft">Add rent, recharge, or your salary. I will remind you, and one tap adds the payment.</p></div>}
      <Link to="/plan/bills/new" className="wide row centre">Add a bill or salary</Link>
    </div>
  );
}

export function BillForm() {
  const { id } = useParams();
  const [params] = useSearchParams();
  const salary = id === 'new' && params.has('salary');
  const bills = useBills();
  const accounts = useAccounts();
  const categories = useCategories();
  const title = salary ? 'Add your salary' : id === 'new' ? 'Add a bill' : 'Change bill';
  if (!bills.data || !accounts.data || !categories.data) return <div className="screen"><BackHeader title={title} /><Wait error={bills.error ?? accounts.error ?? categories.error} retry={() => { bills.refetch(); accounts.refetch(); categories.refetch(); }} /></div>;
  const bill = bills.data.find((b) => b.id === Number(id));
  if (id !== 'new' && !bill) return <div className="screen"><BackHeader title={title} /><div className="glass empty"><div className="label">This bill is gone</div></div></div>;
  return <Form key={id} bill={bill} title={title} salary={salary} found={id === 'new' ? fromLink(params) : {}} />;
}

/** What the money coach found already, such as a payment that comes back every month. He still looks at it and saves it. */
type Found = { name?: string; amount?: number; due?: string; repeats?: Repeat; category?: number };
function fromLink(params: URLSearchParams): Found {
  const amount = Number(params.get('amount')), due = params.get('due') ?? '';
  return {
    name: params.get('name')?.slice(0, 40), amount: Number.isSafeInteger(amount) && amount > 0 ? amount : undefined, due: /^\d{4}-\d{2}-\d{2}$/.test(due) ? due : undefined,
    repeats: REPEATS.find((r) => r.id === params.get('repeats'))?.id, category: Number(params.get('category')) || undefined,
  };
}

function Form({ bill, title, salary, found }: { bill?: Bill; title: string; salary: boolean; found: Found }) {
  const back = useBack();
  const accounts = useAccounts();
  const categories = useCategories();
  const { busy, error, setError, save } = useSave();
  const [moneyIn, setMoneyIn] = useState(bill?.moneyIn ?? salary);
  const [name, setName] = useState(bill?.name ?? found.name ?? (salary ? 'Salary' : ''));
  const [amount, setAmount] = useState(bill || found.amount ? toInput(bill?.amountPaise ?? found.amount!) : '');
  const [category, setCategory] = useState(bill?.categoryId ?? found.category ?? (salary ? usable(categories.data).find((c) => c.kind === 'INCOME' && c.name === 'Salary')?.id : null) ?? null);
  const accountList = usable(accounts.data, bill?.accountId).filter((a) => a.type !== 'INVESTMENT');
  const [account, setAccount] = useState(bill?.accountId ?? accountList[0]?.id ?? null);
  const [repeats, setRepeats] = useState<Repeat>(bill?.repeats ?? found.repeats ?? 'MONTHLY');
  const [due, setDue] = useState(bill?.nextDue ?? found.due ?? indiaToday());
  const [remind, setRemind] = useState(bill?.remindDays ?? (salary ? 0 : 3));
  const items = usable(categories.data, category).filter((c) => c.kind === (moneyIn ? 'INCOME' : 'EXPENSE'));
  const submit = () => {
    const paise = toPaise(amount);
    if (!name.trim()) return setError('Give it a name.');
    if (!paise || paise < 0) return setError('Type an amount above ₹0.');
    if (!category) return setError('Choose a category.');
    if (!due) return setError('Choose a date.');
    const body = { name, amountPaise: paise, categoryId: category, accountId: account, repeats, nextDue: due, remindDays: remind };
    return save(() => api(bill ? `/bills/${bill.id}` : '/bills', bill ? 'PUT' : 'POST', body), moneyIn ? `${name.trim()} saved` : 'Bill saved', { after: () => back('/plan/bills') });
  };
  return (
    <form className="screen" onSubmit={(e) => { e.preventDefault(); void submit(); }}>
      <BackHeader title={title} />
      {!salary && <div role="group" aria-label="Money out or in" className="chips even">
        <button type="button" className="chip" aria-pressed={!moneyIn} onClick={() => { setMoneyIn(false); setCategory(null); }}>I pay this</button>
        <button type="button" className="chip" aria-pressed={moneyIn} onClick={() => { setMoneyIn(true); setCategory(null); }}>I get this</button>
      </div>}
      <div className="stack">
        <Box label="Name" value={name} onChange={(v) => { setName(v); setError(''); }} maxLength={40} placeholder={moneyIn ? 'Salary' : 'Rent, recharge, school fees'} />
        <Box label="Amount" money value={amount} onChange={(v) => { setAmount(v); setError(''); }} />
        <DateBox label={salary ? 'Next pay day' : 'Next date'} value={due} onChange={setDue} />
      </div>
      <section><h2 className="label gap-under">How often?</h2><Chips label="How often" small items={REPEATS} value={repeats} onChange={setRepeats} /></section>
      {!salary && <section><h2 className="label gap-under">Category</h2>{moneyIn ? <Chips label="Category" small items={items} value={category} onChange={setCategory} /> : <CategoryStrip items={items} value={category} onChange={setCategory} />}</section>}
      <section><h2 className="label gap-under">Account</h2><Chips label="Account" small items={accountList} value={account} onChange={setAccount} /></section>
      <section><h2 className="label gap-under">Remind me</h2><Chips label="Remind me" small value={remind} onChange={setRemind}
        items={[{ id: 0, name: 'On the day' }, { id: 1, name: '1 day before' }, { id: 3, name: '3 days before' }, { id: 7, name: '7 days before' }]} /></section>
      <Problem text={error} />
      <button type="submit" className="wide" disabled={busy}>{moneyIn ? 'Save this income' : 'Save bill'}</button>
      {bill && <button type="button" className="link danger" disabled={busy} onClick={() => save(() => api(`/bills/${bill.id}`, 'DELETE'), 'Bill removed', { after: () => back('/plan/bills'), undo: () => api(`/bills/${bill.id}/restore`, 'POST') })}>Remove this bill</button>}
    </form>
  );
}
