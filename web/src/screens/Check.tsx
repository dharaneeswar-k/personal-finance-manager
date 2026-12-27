import { useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { Amt, BackHeader, Box, CategoryStrip, Chips, message, Switch, useToast, Wait } from '../components/ui';
import { api, refreshAll, type Category, type ToCheck, type Txn, type TxnType } from '../lib/api';
import { usable, useAccounts, useCategories } from '../lib/data';
import { dayName, dayOf, indiaToday, timeIn } from '../lib/dates';
import { rupees } from '../lib/money';
import { usePeople } from '../lib/plan';

const BANKS: Record<string, string> = { UNION: 'Union Bank', ICICI: 'ICICI', SLICE: 'slice', OTHER: 'A bank' };
const when = (at: string) => `${dayName(dayOf(at), indiaToday())}, ${timeIn(at)}`;

/** One question at a time. The newest payment comes first, then messages that could not be read. */
export function Check() {
  const list = useQuery({ queryKey: ['to-check'], queryFn: () => api<ToCheck>('/transactions/to-check') });
  const categories = useCategories();
  const toast = useToast();
  const [busy, setBusy] = useState(false);
  if (!list.data || !categories.data) {
    return <div className="screen"><BackHeader title="Payments to check" /><Wait error={list.error ?? categories.error} retry={() => { list.refetch(); categories.refetch(); }} /></div>;
  }
  const { payments, messages } = list.data;
  const count = payments.length + messages.length;
  const run = async (path: string, body: object | undefined, done: string) => {
    setBusy(true);
    try {
      await api(path, 'POST', body);
      toast({ text: done });
    } catch (e) {
      toast({ text: message(e) });
    } finally {
      await refreshAll();
      setBusy(false);
    }
  };
  const first = payments[0];
  const text = messages[0];
  return (
    <div className="screen">
      <BackHeader title="Payments to check">{count > 0 && <span className="badge">{count}</span>}</BackHeader>
      {first ? <Payment key={first.entry.id} payment={first} categories={categories.data} busy={busy} run={run} />
        : text ? <>
          <section className="glass empty">
            <div className="soft">{BANKS[text.bank] ?? text.bank}, {when(text.receivedAt)}</div>
            <h2 className="label">I could not read this message</h2>
            <p className="soft" style={{ overflowWrap: 'anywhere' }}>{text.text === null ? 'It is older than 30 days, so its text was deleted.' : <Amt>{text.text}</Amt>}</p>
          </section>
          <div className="stack">
            <Link to="/add" className="wide row centre">Add it by hand</Link>
            <button type="button" className="chip" disabled={busy} onClick={() => run(`/sms/messages/${text.id}/done`, undefined, 'Removed from this list')}>Done, remove it</button>
          </div>
          <p className="soft">Names, account numbers and balances are hidden here and never saved.</p>
        </> : <div className="glass empty"><div className="label">All clear</div><p className="soft">Every payment has a category.</p><Link to="/" className="link row">Go to Home</Link></div>}
    </div>
  );
}

type Kind = 'plain' | 'refund' | 'transfer' | 'invest' | 'person';
type Run = (path: string, body: object | undefined, done: string) => Promise<void>;

function Payment({ payment, categories, busy, run }: { payment: ToCheck['payments'][number]; categories: Category[]; busy: boolean; run: Run }) {
  const { entry, maybeSame, maybeTransfer } = payment;
  const accounts = useAccounts();
  const navigate = useNavigate();
  const invest = accounts.data?.find((a) => a.type === 'INVESTMENT');
  const moneyIn = entry.amountPaise > 0;
  const [notSame, setNotSame] = useState(false);
  const [notTransfer, setNotTransfer] = useState(false);
  const [kind, setKind] = useState<Kind>('plain');
  const [always, setAlways] = useState(false);
  const [category, setCategory] = useState(entry.categoryId);
  const income = moneyIn && kind === 'plain';
  const items = usable(categories, entry.categoryId).filter((c) => c.kind === (income ? 'INCOME' : 'EXPENSE'));
  const choose = (k: Kind) => { setKind(k); setCategory(k === 'plain' ? entry.categoryId : null); };
  const save = () => run(`/transactions/${entry.id}/answer`, { categoryId: category, refund: kind === 'refund', always: always && kind === 'plain' }, 'Saved');

  return <>
    <section className="card">
      <h2 className="card-label" style={{ overflowWrap: 'anywhere' }}>{entry.merchant ?? (moneyIn ? 'Money came in' : 'Money went out')}</h2>
      <Amt block className={`big ${rupees(Math.abs(entry.amountPaise)).length > 7 ? 'long' : 'mid'}`}>{rupees(Math.abs(entry.amountPaise))}</Amt>
      <div className="card-line card-part"><span>{moneyIn ? 'Into' : 'From'} {entry.account}</span><span>{when(entry.at)}</span></div>
    </section>
    {maybeSame && !notSame ? (
      <Question title="Did you add this yourself already?" other={maybeSame} busy={busy} yes="Yes, same payment" no="No, two payments"
        onYes={() => run(`/transactions/${entry.id}/same-as/${maybeSame.id}`, undefined, 'Kept the one you added')} onNo={() => setNotSame(true)} />
    ) : maybeTransfer && !notTransfer ? (
      <Question title="Did you move this between your own accounts?" other={maybeTransfer} busy={busy} yes="Yes, a transfer" no="No"
        onYes={() => run('/transactions/link-transfer', moneyIn ? { outId: maybeTransfer.id, inId: entry.id } : { outId: entry.id, inId: maybeTransfer.id }, 'Saved as a transfer')} onNo={() => setNotTransfer(true)} />
    ) : <>
      <Chips<Kind> label="Kind of payment" small value={kind} onChange={choose}
        items={[{ id: 'plain', name: moneyIn ? 'Income' : 'I spent it' }, ...(moneyIn ? [{ id: 'refund' as const, name: 'A refund' }] : []), { id: 'transfer', name: 'My own transfer' }, ...(moneyIn ? [] : [{ id: 'invest' as const, name: 'An investment' }]), { id: 'person', name: 'A friend' }]} />
      {kind === 'transfer' ? (
        <section>
          <h2 className="label" style={{ marginBottom: 10 }}>{moneyIn ? 'Which account did it come from?' : 'Which account did it go to?'}</h2>
          <Chips label="Other account" small value={null} items={usable(accounts.data).filter((a) => a.id !== entry.accountId && a.type !== 'INVESTMENT')}
            onChange={(a) => { if (!busy) void run('/transactions/link-transfer', { id: entry.id, otherAccountId: a }, 'Saved as a transfer'); }} />
        </section>
      ) : kind === 'invest' ? <>
        <p className="soft">FD, SIP, stocks or gold. It will not count as spending. Next, add what you bought in Investments.</p>
        <button type="button" className="wide" disabled={busy || !invest} onClick={async () => { await run('/transactions/link-transfer', { id: entry.id, otherAccountId: invest!.id }, 'Saved as an investment'); navigate('/investments/add'); }}>Save as an investment</button>
      </> : kind === 'person' ? <Friend entry={entry} moneyIn={moneyIn} busy={busy} run={run} /> : <>
        <section>
          <h2 className="label" style={{ marginBottom: 10 }}>{kind === 'refund' ? 'What was the refund for?' : moneyIn ? 'Where did it come from?' : 'What was this for?'}</h2>
          {income ? <Chips label="Where it came from" items={items} value={category} onChange={setCategory} /> : <CategoryStrip items={items} value={category} onChange={setCategory} />}
        </section>
        {entry.merchant && kind === 'plain' && <Switch on={always} onChange={setAlways} title={moneyIn ? 'Always use this for this sender' : 'Always use this for this shop'} detail="Then I will not ask next time" />}
        <button type="button" className="wide" disabled={busy || category === null} onClick={save}>Save</button>
      </>}
    </>}
    <Link to={`/entry/${entry.id}`} className="link row centre">Open this entry</Link>
  </>;
}

function Friend({ entry, moneyIn, busy, run }: { entry: Txn; moneyIn: boolean; busy: boolean; run: Run }) {
  const people = usePeople();
  const [who, setWho] = useState<number | null>(null);
  const [name, setName] = useState('');
  const options: { id: TxnType; name: string }[] = moneyIn ? [{ id: 'REPAYMENT_IN', name: 'They paid me back' }, { id: 'BORROWED', name: 'I borrowed it' }] : [{ id: 'LENT', name: 'I lent it' }, { id: 'REPAYMENT_OUT', name: 'I paid them back' }];
  const [type, setType] = useState(options[0]!.id);
  const save = async () => {
    const id = name.trim() ? (await api<{ id: number }>('/people', 'POST', { name })).id : who;
    await run(`/people/${id}/assign`, { txnId: entry.id, type }, 'Saved');
  };
  return (
    <div className="stack">
      <Chips label="What happened" small items={options} value={type} onChange={setType} />
      {!!people.data?.people.length && <Chips label="Who" small items={people.data.people} value={name ? null : who} onChange={(p) => { setWho(p); setName(''); }} />}
      <Box label="Someone new" value={name} onChange={setName} maxLength={40} placeholder="Name" />
      <button type="button" className="wide" disabled={busy || (!who && !name.trim())} onClick={save}>Save</button>
    </div>
  );
}

function Question({ title, other, yes, no, busy, onYes, onNo }: { title: string; other: Txn; yes: string; no: string; busy: boolean; onYes: () => void; onNo: () => void }) {
  return <>
    <section>
      <h2 className="label">{title}</h2>
      <div className="glass list" style={{ marginTop: 10 }}>
        <div>
          <div className="cut"><div className="label cut">{other.name}</div><div className="soft cut">{other.account}, {when(other.at)}</div></div>
          <Amt block className="list-amount">{rupees(Math.abs(other.amountPaise))}</Amt>
        </div>
      </div>
    </section>
    <div className="stack">
      <button type="button" className="wide" disabled={busy} onClick={onYes}>{yes}</button>
      <button type="button" className="chip" disabled={busy} onClick={onNo}>{no}</button>
    </div>
  </>;
}
