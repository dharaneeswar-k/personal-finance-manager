import { useQuery } from '@tanstack/react-query';
import { useDeferredValue, useState } from 'react';
import { useParams } from 'react-router';
import { Amt, BackHeader, Box, Chips, DateBox, Problem, Switch, useBack, useSave, Wait } from '../../components/ui';
import { api, type Account } from '../../lib/api';
import { usable, useAccounts } from '../../lib/data';
import { addDays, indiaToday } from '../../lib/dates';
import type { Scheme } from '../../lib/invest';
import { rupees, toPaise } from '../../lib/money';

const WORDS = {
  stock: { type: 'STOCK', title: 'Add a stock', count: 'How many shares', one: 'Price for one share' },
  fund: { type: 'FUND', title: 'Add a mutual fund', count: 'Units', one: 'Price for one unit' },
  gold: { type: 'GOLD', title: 'Add gold', count: 'Grams', one: 'Price for one gram' },
} as const;

/** A count such as 12.5 or 1,000. Null when it is not one. */
export const toCount = (text: string) => { const t = text.replaceAll(',', '').trim(); return /^\d{1,12}(\.\d{1,4})?$/.test(t) && Number(t) > 0 ? t : null; };

export function AddHolding() {
  const kind = useParams().kind as keyof typeof WORDS;
  const accounts = useAccounts();
  if (!WORDS[kind]) return <div className="screen"><BackHeader title="Add" /></div>;
  if (!accounts.data) return <div className="screen"><BackHeader title={WORDS[kind].title} /><Wait error={accounts.error} retry={() => accounts.refetch()} /></div>;
  return <Form key={kind} kind={kind} accounts={usable(accounts.data).filter((a) => a.type !== 'INVESTMENT')} />;
}

function Form({ kind, accounts }: { kind: keyof typeof WORDS; accounts: Account[] }) {
  const words = WORDS[kind];
  const back = useBack();
  const { busy, error, setError, save } = useSave();
  const [name, setName] = useState(kind === 'gold' ? 'Gold' : '');
  const [scheme, setScheme] = useState<Scheme | null>(null);
  const [symbol, setSymbol] = useState('');
  const [purity, setPurity] = useState(24);
  const [count, setCount] = useState('');
  const [paid, setPaid] = useState('');
  const [date, setDate] = useState(indiaToday());
  const [account, setAccount] = useState(accounts[0]?.id ?? 0);
  const [sip, setSip] = useState(false);
  const [sipAmount, setSipAmount] = useState('');
  const [sipNext, setSipNext] = useState(addDays(indiaToday(), 30));
  const quantity = toCount(count);
  const paise = toPaise(paid) ?? 0;
  const each = quantity && paise > 0 ? Math.round(paise / Number(quantity)) : 0;
  const clear = <T,>(set: (v: T) => void) => (v: T) => { set(v); setError(''); };

  const submit = () => {
    if (!name.trim()) return setError(kind === 'fund' ? 'Search for your fund, or type its name.' : 'Type a name.');
    if (!quantity) return setError(kind === 'stock' ? 'Type how many shares.' : kind === 'fund' ? 'Type how many units. Your statement shows it.' : 'Type how many grams.');
    if (paise <= 0) return setError('Type what you paid in all.');
    if (!date) return setError('Choose a date.');
    const monthly = toPaise(sipAmount);
    if (sip && (!monthly || monthly < 0)) return setError('Type the SIP amount.');
    if (sip && !sipNext) return setError('Choose the next SIP date.');
    return save(() => api('/investments', 'POST', {
      type: words.type, name, code: kind === 'stock' ? symbol : scheme?.code, purity: kind === 'gold' ? purity : undefined,
      buy: { quantity, costPaise: paise, date, accountId: account },
      sip: sip ? { amountPaise: monthly, day: Number(sipNext.slice(8)), accountId: account, nextDue: sipNext } : undefined,
    }), 'Saved', { after: () => back('/investments') });
  };

  return (
    <form className="screen" onSubmit={(e) => { e.preventDefault(); void submit(); }}>
      <BackHeader title={words.title} />
      {kind === 'gold' ? (
        <section><h2 className="label gap-under">Purity</h2><Chips label="Purity" items={[{ id: 24, name: '24 carat' }, { id: 22, name: '22 carat' }, { id: 18, name: '18 carat' }]} value={purity} onChange={setPurity} /></section>
      ) : kind === 'fund' ? <FundSearch name={name} chosen={scheme} onName={(v) => { clear(setName)(v); setScheme(null); }} onChoose={(s) => { setScheme(s); setName(s.name); setError(''); }} /> : null}
      <section className="stack">
        {kind === 'stock' && <>
          <Box label="Company" value={name} onChange={clear(setName)} maxLength={80} placeholder="Company name" />
          <Box label="Short name on NSE or BSE, if you know it" value={symbol} onChange={(v) => setSymbol(v.toUpperCase())} maxLength={20} placeholder="Optional" />
        </>}
        <Box label={words.count} number value={count} onChange={clear(setCount)} />
        <Box label="You paid in all, with charges" money value={paid} onChange={clear(setPaid)} />
        <DateBox label="Bought on" value={date} max={indiaToday()} onChange={setDate} />
      </section>
      <section><h2 className="label gap-under">Paid from</h2><Chips label="Paid from" small items={accounts} value={account} onChange={setAccount} /></section>
      {kind === 'fund' && <div className="stack">
        <Switch on={sip} onChange={setSip} title="Monthly SIP" detail="I remind you, and one tap adds the units" />
        {sip && <><Box label="SIP amount" money value={sipAmount} onChange={clear(setSipAmount)} /><DateBox label="Next SIP" value={sipNext} min={indiaToday()} onChange={setSipNext} /></>}
      </div>}
      <section aria-live="polite" className="card">
        <div className="card-label">{words.one}</div>
        <Amt block className={`big ${rupees(each).length > 9 ? 'long' : 'mid'}`}>{rupees(each)}</Amt>
        <div className="card-line card-part"><span>You put in</span><Amt>{rupees(Math.max(0, paise))}</Amt></div>
      </section>
      <div className="last">
        <Problem text={error} />
        <button type="submit" className="wide" disabled={busy}>Save</button>
        <p className="note centre-text">This is a transfer, not spending. Your daily limit stays the same.</p>
      </div>
    </form>
  );
}

function FundSearch({ name, chosen, onName, onChoose }: { name: string; chosen: Scheme | null; onName: (v: string) => void; onChoose: (s: Scheme) => void }) {
  const text = useDeferredValue(name.trim());
  const found = useQuery({ queryKey: ['funds', text], enabled: text.length >= 3 && !chosen, queryFn: () => api<Scheme[]>(`/funds/search?q=${encodeURIComponent(text)}`) });
  return (
    <section className="stack">
      <Box label="Fund" value={name} onChange={onName} maxLength={200} placeholder="Search by name" />
      {chosen ? <p className="soft">Price for one unit: <Amt>₹{chosen.nav}</Amt>. It updates by itself every night.</p>
        : found.data?.length ? <div role="group" aria-label="Funds found" className="glass list found">
          {found.data.map((s) => <button key={s.code} type="button" onClick={() => onChoose(s)}><span className="label">{s.name}</span></button>)}
        </div>
          : found.data ? <p className="soft">Not in the list yet. You can keep this name and type its price yourself.</p>
            : <p className="soft">Direct and Regular, and Growth and IDCW, are different funds. Choose the full name on your statement.</p>}
    </section>
  );
}
