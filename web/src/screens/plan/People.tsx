import { useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router';
import { Amt, BackHeader, Box, Chips, DateBox, Problem, useBack, useSave, Wait } from '../../components/ui';
import { api, newKey, type Txn, type TxnType } from '../../lib/api';
import { usable, useAccounts } from '../../lib/data';
import { dayName, indiaToday } from '../../lib/dates';
import { rupees, toPaise } from '../../lib/money';
import { usePeople, type Person } from '../../lib/plan';

const KINDS: { id: TxnType; name: string }[] = [
  { id: 'LENT', name: 'I gave them money' }, { id: 'REPAYMENT_IN', name: 'They paid me back' },
  { id: 'BORROWED', name: 'They gave me money' }, { id: 'REPAYMENT_OUT', name: 'I paid them back' },
];
const WORDS: Partial<Record<TxnType, string>> = { LENT: 'You gave', REPAYMENT_IN: 'They paid back', BORROWED: 'They gave you', REPAYMENT_OUT: 'You paid back' };
const state = (paise: number) => (paise > 0 ? 'owes you' : paise < 0 ? 'you owe them' : 'settled');

export function People() {
  const people = usePeople();
  const navigate = useNavigate();
  const { busy, error, setError, save } = useSave();
  const [name, setName] = useState('');
  if (!people.data) return <div className="screen"><BackHeader title="Lent and borrowed" /><Wait error={people.error} retry={() => people.refetch()} /></div>;
  const { owedToMePaise, iOwePaise, people: list } = people.data;
  const add = () => {
    if (!name.trim()) return setError('Type a name.');
    let id = 0;
    return save(async () => { id = (await api<{ id: number }>('/people', 'POST', { name })).id; }, 'Person added', { after: () => navigate(`/plan/people/${id}`) });
  };
  return (
    <div className="screen">
      <BackHeader title="Lent and borrowed" />
      {list.length > 0 && <section className="card">
        <h2 className="card-label">People owe you</h2>
        <Amt block className={`big ${rupees(owedToMePaise).length > 8 ? 'long' : 'mid'}`}>{rupees(owedToMePaise)}</Amt>
        <div className="card-line card-part"><span>You owe people</span><Amt>{rupees(iOwePaise)}</Amt></div>
      </section>}
      {list.length ? <div className="glass list">
        {list.map((p) => (
          <Link key={p.id} to={`/plan/people/${p.id}`}>
            <div className="cut"><div className="label cut">{p.name}</div><div className="soft">{state(p.balancePaise)}</div></div>
            <Amt className={`list-amount${p.balancePaise > 0 ? ' in' : ''}`}>{rupees(Math.abs(p.balancePaise))}</Amt>
          </Link>
        ))}
      </div> : <div className="glass empty"><div className="label">Nobody here yet</div><p className="soft">When you give or take money from a friend, note it here. It does not count as spending.</p></div>}
      <form className="stack" onSubmit={(e) => { e.preventDefault(); void add(); }}>
        <Box label="Name" value={name} onChange={(v) => { setName(v); setError(''); }} maxLength={40} placeholder="Who is it?" />
        <Problem text={error} />
        <button type="submit" className="wide" disabled={busy}>Add person</button>
      </form>
    </div>
  );
}

export function PersonPage() {
  const id = Number(useParams().id);
  const people = usePeople();
  if (!people.data) return <div className="screen"><BackHeader title="Lent and borrowed" /><Wait error={people.error} retry={() => people.refetch()} /></div>;
  const person = people.data.people.find((p) => p.id === id);
  if (!person) return <div className="screen"><BackHeader title="Lent and borrowed" /><div className="glass empty"><div className="label">Nobody here</div></div></div>;
  return <Open key={id} person={person} />;
}

function Open({ person: p }: { person: Person }) {
  const back = useBack();
  const accounts = useAccounts();
  const { busy, error, setError, save } = useSave();
  const [kind, setKind] = useState<TxnType>(p.balancePaise > 0 ? 'REPAYMENT_IN' : p.balancePaise < 0 ? 'REPAYMENT_OUT' : 'LENT');
  const [amount, setAmount] = useState('');
  const [chosen, setAccount] = useState<number | null>(null);
  const [date, setDate] = useState(indiaToday());
  const key = useRef(newKey());
  const list = usable(accounts.data).filter((a) => a.type !== 'INVESTMENT');
  const account = chosen ?? list[0]?.id ?? null;
  const submit = () => {
    const paise = toPaise(amount);
    if (!paise || paise < 0) return setError('Type an amount above ₹0.');
    let entry: Txn;
    return save(async () => { entry = await api<Txn>(`/people/${p.id}/entries`, 'POST', { type: kind, amountPaise: paise, accountId: account, date: date || undefined, clientKey: key.current }); },
      'Saved', { after: () => { setAmount(''); key.current = newKey(); }, undo: () => api(`/transactions/${entry.id}`, 'DELETE') });
  };
  return (
    <form className="screen" onSubmit={(e) => { e.preventDefault(); void submit(); }}>
      <BackHeader title={p.name} />
      <section className="card">
        <h2 className="card-label">{p.balancePaise > 0 ? 'Owes you' : p.balancePaise < 0 ? 'You owe' : 'All settled'}</h2>
        <Amt block className={`big ${rupees(Math.abs(p.balancePaise)).length > 8 ? 'long' : 'mid'}`}>{rupees(Math.abs(p.balancePaise))}</Amt>
      </section>
      <Chips label="What happened" small items={KINDS} value={kind} onChange={setKind} />
      <div className="stack">
        <Box label="Amount" money value={amount} onChange={(v) => { setAmount(v); setError(''); }} />
        <DateBox label="Date" value={date} max={indiaToday()} onChange={setDate} />
      </div>
      <Chips label="Account" small items={list} value={account} onChange={setAccount} />
      <Problem text={error} />
      <button type="submit" className="wide" disabled={busy}>Save</button>
      {p.entries.length > 0 && <div className="glass list">
        {p.entries.map((e) => (
          <Link key={e.id} to={`/entry/${e.id}`}>
            <div className="cut"><div className="label">{WORDS[e.type] ?? e.name}</div><div className="soft">{dayName(e.date, indiaToday())}, {e.account}</div></div>
            <Amt className="list-amount">{rupees(Math.abs(e.amountPaise))}</Amt>
          </Link>
        ))}
      </div>}
      {p.balancePaise === 0 && <button type="button" className="link danger" disabled={busy} onClick={() => save(() => api(`/people/${p.id}`, 'DELETE'), 'Removed from this list', { after: () => back('/plan/people') })}>Remove from this list</button>}
    </form>
  );
}
