import { useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { useNavigate, useParams } from 'react-router';
import { Icon } from '../components/Icon';
import { BackHeader, Box, CategoryStrip, Chips, message, useToast, Wait } from '../components/ui';
import { api, newKey, queries, refreshAll, type Account, type Category, type Txn } from '../lib/api';
import { usable, useAccounts, useCategories } from '../lib/data';
import { indiaToday } from '../lib/dates';
import { rupees, toInput, toPaise } from '../lib/money';

const TITLES: Record<string, string> = {
  EXPENSE: 'Expense', INCOME: 'Income', TRANSFER_OUT: 'Transfer', TRANSFER_IN: 'Transfer', REFUND: 'Refund',
  LENT: 'Lent', BORROWED: 'Borrowed', REPAYMENT_IN: 'Paid back', REPAYMENT_OUT: 'Paid back',
};

export function Entry() {
  const { id } = useParams();
  const entry = useQuery({ queryKey: ['entry', id], queryFn: () => api<Txn>(`/transactions/${id}`), gcTime: 0 });
  const accounts = useAccounts();
  const categories = useCategories();
  if (!entry.data || !accounts.data || !categories.data) {
    return <div className="screen"><BackHeader title="Entry" /><Wait error={entry.error ?? accounts.error ?? categories.error} retry={() => { entry.refetch(); accounts.refetch(); categories.refetch(); }} /></div>;
  }
  // A new key starts the form again when the saved entry changes, for example after a split.
  return <Edit key={JSON.stringify(entry.data)} txn={entry.data} accounts={accounts.data} categories={categories.data} />;
}

type Panel = null | 'split' | 'transfer' | 'refund';

function Edit({ txn, accounts, categories }: { txn: Txn; accounts: Account[]; categories: Category[] }) {
  const navigate = useNavigate();
  const toast = useToast();
  const transfer = txn.type === 'TRANSFER_OUT' || txn.type === 'TRANSFER_IN';
  const swap = txn.type === 'TRANSFER_IN';
  const [amount, setAmount] = useState(toInput(Math.abs(txn.amountPaise)));
  const [from, setFrom] = useState<number | null>(swap ? txn.toAccountId : txn.accountId);
  const [to, setTo] = useState<number | null>(swap ? txn.accountId : txn.toAccountId);
  const [category, setCategory] = useState(txn.categoryId);
  const [note, setNote] = useState(txn.note ?? '');
  const [date, setDate] = useState(txn.date);
  const [panel, setPanel] = useState<Panel>(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const accountList = usable(accounts, txn.accountId).filter((a) => a.type !== 'INVESTMENT' || a.id === txn.accountId || a.id === txn.toAccountId);
  const kind = txn.type === 'INCOME' ? 'INCOME' : 'EXPENSE';
  const list = usable(categories, txn.categoryId).filter((c) => c.kind === kind);
  const split = txn.parts.length > 0;

  const run = async (work: () => Promise<unknown>, done: string, undo?: () => Promise<unknown>, leave = true) => {
    setBusy(true);
    setError('');
    try {
      await work();
      await refreshAll();
      if (leave) void (window.history.state?.idx > 0 ? navigate(-1) : navigate('/'));
      else await queries.invalidateQueries({ queryKey: ['entry'] });
      toast({ text: done, undo });
    } catch (e) {
      setError(message(e));
    } finally {
      setBusy(false);
    }
  };
  const save = () => {
    const paise = toPaise(amount);
    if (!paise || paise < 0) return setError('Type an amount above ₹0.');
    return run(() => api(`/transactions/${txn.id}`, 'PATCH', {
      amountPaise: paise, accountId: from, toAccountId: transfer ? to : undefined, categoryId: split ? undefined : category, note, date,
    }), 'Changes saved');
  };
  const remove = () => run(() => api(`/transactions/${txn.id}`, 'DELETE'), 'Deleted', () => api(`/transactions/${txn.id}/restore`, 'POST').then(() => refreshAll()));

  return (
    <div className="screen">
      <BackHeader title={TITLES[txn.type]!} />
      <div className="stack">
        {txn.merchant && <div className="label">{txn.merchant}</div>}
        <Box money label="Amount" value={amount} onChange={setAmount} />
        <Box label="Note" value={note} onChange={setNote} maxLength={200} />
        <label className="glass box line"><span className="soft">Date</span><input type="date" required max={indiaToday()} value={date} onChange={(e) => e.target.value && setDate(e.target.value)} /></label>
      </div>
      {split ? (
        <section>
          <h2 className="label">Split</h2>
          <div className="glass list" style={{ marginTop: 10 }}>{txn.parts.map((p, i) => <div key={i}><span className="label">{p.category}</span><span className="list-amount">{rupees(p.amountPaise)}</span></div>)}</div>
        </section>
      ) : !transfer && (txn.type === 'EXPENSE' || txn.type === 'REFUND') ? <section><h2 className="label" style={{ marginBottom: 10 }}>Category</h2><CategoryStrip items={list} value={category} onChange={setCategory} /></section>
        : txn.type === 'INCOME' && <section><h2 className="label" style={{ marginBottom: 10 }}>Where it came from</h2><Chips label="Where it came from" items={list} value={category} onChange={setCategory} /></section>}
      <section>
        <h2 className="label" style={{ marginBottom: 10 }}>{transfer ? 'From' : 'Account'}</h2>
        <Chips label={transfer ? 'From account' : 'Account'} small items={accountList} value={from} onChange={setFrom} />
        {transfer && <><h2 className="label" style={{ margin: '14px 0 10px' }}>To</h2><Chips label="To account" small items={accountList} value={to} onChange={setTo} /></>}
      </section>
      {error && <p className="error" role="alert">{error}</p>}
      <button type="button" className="wide" disabled={busy} onClick={save}>Save changes</button>

      {panel === 'split' && <Split txn={txn} categories={list} busy={busy} onSave={(parts) => run(() => api(`/transactions/${txn.id}/split`, 'POST', { parts }), 'Split saved', undefined, false)} />}
      {panel === 'transfer' && (
        <section>
          <h2 className="label" style={{ marginBottom: 10 }}>{txn.type === 'EXPENSE' ? 'Where did the money go?' : 'Where did the money come from?'}</h2>
          <Chips label="Other account" small items={accountList.filter((a) => a.id !== txn.accountId)} value={null}
            onChange={(a) => run(() => api('/transactions/link-transfer', 'POST', { id: txn.id, otherAccountId: a }), 'Marked as a transfer')} />
        </section>
      )}
      {panel === 'refund' && <Refund txn={txn} busy={busy} onSave={(body) => run(() => api('/transactions', 'POST', body), 'Refund saved')} />}
      <div className="glass list">
        {txn.type === 'EXPENSE' && !split && <Action text="Split into parts" onClick={() => setPanel('split')} />}
        {split && <Action text="Remove the split" onClick={() => run(() => api(`/transactions/${txn.id}/split`, 'POST', { parts: [] }), 'Split removed', undefined, false)} />}
        {(txn.type === 'EXPENSE' || txn.type === 'INCOME') && <Action text="This was a transfer" onClick={() => setPanel('transfer')} />}
        {txn.type === 'EXPENSE' && <Action text="I got a refund for this" onClick={() => setPanel('refund')} />}
        <button type="button" className="label loss" disabled={busy} onClick={remove}>Delete</button>
      </div>
    </div>
  );
}

const Action = ({ text, onClick }: { text: string; onClick: () => void }) =>
  <button type="button" className="label" onClick={onClick}><span>{text}</span><Icon name="line-chevron" /></button>;

function Split({ txn, categories, busy, onSave }: { txn: Txn; categories: Category[]; busy: boolean; onSave: (parts: { categoryId: number; amountPaise: number }[]) => void }) {
  const total = Math.abs(txn.amountPaise);
  const other = categories.find((c) => c.id !== txn.categoryId)!;
  const [parts, setParts] = useState([{ category: txn.categoryId ?? categories[0]!.id, amount: '' }, { category: other.id, amount: '' }]);
  const change = (i: number, value: Partial<(typeof parts)[number]>) => setParts((all) => all.map((p, n) => (n === i ? { ...p, ...value } : p)));
  const sums = parts.map((p) => toPaise(p.amount) ?? 0);
  const left = total - sums.reduce((a, b) => a + b, 0);
  return (
    <section className="stack">
      <h2 className="label">Split {rupees(total)}</h2>
      {parts.map((p, i) => (
        <div key={i} className="glass box line">
          <select aria-label={`Category of part ${i + 1}`} style={{ textAlign: 'left' }} value={p.category} onChange={(e) => change(i, { category: Number(e.target.value) })}>{categories.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</select>
          <input aria-label={`Amount of part ${i + 1}`} inputMode="decimal" placeholder="₹0" size={9} value={p.amount} onChange={(e) => change(i, { amount: e.target.value.replace(/[^0-9.,]/g, '') })} />
        </div>
      ))}
      <div className="row"><span className="soft">{left === 0 ? 'Adds up' : left > 0 ? `${rupees(left)} left to place` : `${rupees(-left)} too much`}</span>
        <button type="button" className="link" onClick={() => setParts([...parts, { category: other.id, amount: left > 0 ? toInput(left) : '' }])}>Add a part</button></div>
      <button type="button" className="chip on" disabled={busy || left !== 0 || sums.some((s) => s <= 0)} onClick={() => onSave(parts.map((p, i) => ({ categoryId: p.category, amountPaise: sums[i]! })))}>Save split</button>
    </section>
  );
}

function Refund({ txn, busy, onSave }: { txn: Txn; busy: boolean; onSave: (body: object) => void }) {
  const [amount, setAmount] = useState(toInput(Math.abs(txn.amountPaise)));
  const [key] = useState(newKey);
  const paise = toPaise(amount) ?? 0;
  return (
    <section className="stack">
      <Box money label="How much came back?" value={amount} onChange={setAmount} />
      <button type="button" className="chip on" disabled={busy || paise <= 0}
        onClick={() => onSave({ type: 'REFUND', amountPaise: paise, accountId: txn.accountId, refundOf: txn.id, categoryId: txn.categoryId ?? txn.parts[0]?.categoryId, note: `Refund, ${txn.name}`.slice(0, 200), clientKey: key })}>Save refund</button>
    </section>
  );
}
