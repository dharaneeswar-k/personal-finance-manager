import { useState } from 'react';
import { Link, useParams } from 'react-router';
import { Amt, BackHeader, Box, Chips, DateBox, Problem, useBack, useSave, Wait } from '../../components/ui';
import { api, type Account } from '../../lib/api';
import { usable, useAccounts } from '../../lib/data';
import { indiaToday } from '../../lib/dates';
import type { Scheme } from '../../lib/invest';
import { rupees, toPaise } from '../../lib/money';
import { FundSearch } from './FundSearch';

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
  const [now, setNow] = useState('');
  const [account, setAccount] = useState(accounts[0]?.id ?? 0);
  const quantity = toCount(count);
  const paise = toPaise(paid) ?? 0;
  const each = quantity && paise > 0 ? Math.round(paise / Number(quantity)) : 0;
  const clear = <T,>(set: (v: T) => void) => (v: T) => { set(v); setError(''); };

  const submit = () => {
    if (!name.trim()) return setError(kind === 'fund' ? 'Search for your fund, or type its name.' : 'Type a name.');
    if (!quantity) return setError(kind === 'stock' ? 'Type how many shares.' : kind === 'fund' ? 'Type how many units. Your statement shows it.' : 'Type how many grams.');
    if (paise <= 0) return setError('Type what you paid in all.');
    if (!date) return setError('Choose a date.');
    if (now && !toCount(now)) return setError('Type a price above ₹0.');
    return save(() => api('/investments', 'POST', {
      type: words.type, name, code: kind === 'stock' ? symbol : scheme?.code, purity: kind === 'gold' ? purity : undefined, priceToday: toCount(now) ?? undefined,
      buy: { quantity, costPaise: paise, date, accountId: account },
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
      {kind === 'gold' && <section className="stack">
        <Box label={`Shop price today, 1 gram of ${purity} carat`} money value={now} onChange={clear(setNow)} />
        <p className="soft">Type it one time. After that it goes up and down by itself every night, like the gold market.</p>
      </section>}
      <section><h2 className="label gap-under">Paid from</h2><Chips label="Paid from" small items={accounts} value={account} onChange={setAccount} /></section>
      {kind === 'fund' && <p className="soft">Do you buy it every month? <Link to="/investments/add/sip" replace className="link-text">Add a SIP</Link></p>}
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
