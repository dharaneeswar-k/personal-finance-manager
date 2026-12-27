import { useQuery } from '@tanstack/react-query';
import { useRef, useState } from 'react';
import { useNavigate } from 'react-router';
import { Icon } from '../components/Icon';
import { Box, CategoryStrip, Chips, DateBox, message, Switch, useBack, useToast } from '../components/ui';
import { api, newKey, notReached, refreshAll, type Favourite, type Txn } from '../lib/api';
import { usable, useAccounts, useCategories } from '../lib/data';
import { indiaToday } from '../lib/dates';
import { sendLater } from '../lib/offline';
import { press, rupees, toPaise, typedRupees } from '../lib/money';

const KINDS = [['EXPENSE', 'Expense'], ['INCOME', 'Income'], ['TRANSFER_OUT', 'Transfer']] as const;
type Kind = (typeof KINDS)[number][0];
const LAST = 'last-account';
const lastAccount = () => { try { return Number(localStorage.getItem(LAST)) || null; } catch { return null; } };
const keepAccount = (id: number) => { try { localStorage.setItem(LAST, String(id)); } catch { /* private mode */ } };
const KEYS = ['1', '2', '3', '4', '5', '6', '7', '8', '9', '.', '0', 'back'];

/** Without the empty ones, so they do not hide the date of today. */
const clean = (body: object) => Object.fromEntries(Object.entries(body).filter(([, v]) => v !== undefined));

export function Add() {
  const navigate = useNavigate();
  const back = useBack();
  const toast = useToast();
  const accounts = useAccounts();
  const categories = useCategories();
  const favourites = useQuery({ queryKey: ['favourites'], queryFn: () => api<Favourite[]>('/favourites') });
  const [kind, setKind] = useState<Kind>('EXPENSE');
  const [amount, setAmount] = useState('');
  const [category, setCategory] = useState<number | null>(null);
  const [chosen, setAccount] = useState<number | null>(lastAccount);
  const [to, setTo] = useState<number | null>(null);
  const [note, setNote] = useState('');
  const [date, setDate] = useState('');
  const [more, setMore] = useState(false);
  const [favourite, setFavourite] = useState(false);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const key = useRef(newKey()); // stays the same when he retries, so nothing is saved twice

  const accountList = usable(accounts.data).filter((a) => a.type !== 'INVESTMENT');
  const account = accountList.some((a) => a.id === chosen) ? chosen : accountList[0]?.id ?? null;
  const expense = usable(categories.data).filter((c) => c.kind === 'EXPENSE').sort((a, b) => b.uses - a.uses);
  const income = usable(categories.data).filter((c) => c.kind === 'INCOME');
  const paise = toPaise(amount) ?? 0;
  const text = typedRupees(amount);
  const what = kind === 'EXPENSE' ? 'expense' : kind === 'INCOME' ? 'income' : 'transfer';

  const problem = () => {
    if (paise <= 0) return 'Type an amount first.';
    if (!account) return 'Choose an account.';
    if (kind === 'TRANSFER_OUT') return !to ? 'Choose where the money went.' : to === account ? 'Choose two different accounts.' : '';
    if (!category) return kind === 'EXPENSE' ? 'Choose a category.' : 'Choose where it came from.';
    if (favourite && kind === 'EXPENSE' && !note.trim()) return 'Type a note. It becomes the name of the favourite.';
    return '';
  };

  const send = async (body: object, done: string, keep: number) => {
    setBusy(true);
    setError('');
    try {
      const saved = await api<Txn>('/transactions', 'POST', { ...body, clientKey: key.current });
      keepAccount(keep);
      if (favourite && kind === 'EXPENSE') {
        await api('/favourites', 'POST', { name: note, amountPaise: paise, categoryId: category, accountId: account });
      }
      await refreshAll();
      navigate('/', { replace: true });
      toast({ text: done, undo: () => api(`/transactions/${saved.id}`, 'DELETE').then(() => refreshAll()) });
    } catch (e) {
      if (notReached(e) && !favourite) {
        keepAccount(keep);
        sendLater({ date: indiaToday(), ...clean(body), clientKey: key.current });
        navigate('/', { replace: true });
        return toast({ text: 'Saved on this phone. I will send it when you are online.' });
      }
      setError(message(e));
      setBusy(false);
    }
  };

  const save = () => {
    const wrong = problem();
    if (wrong) return setError(wrong);
    return send(
      { type: kind, amountPaise: paise, accountId: account, note, date: date || undefined, ...(kind === 'TRANSFER_OUT' ? { toAccountId: to } : { categoryId: category }) },
      `${what[0]!.toUpperCase()}${what.slice(1)} saved`, account!,
    );
  };

  return (
    <div className="screen add">
      <h1 className="sr">Add a transaction</h1>
      <header className="add-head">
        <button type="button" className="glass round" aria-label="Back" onClick={() => back()}><Icon name="line-back" /></button>
        {KINDS.map(([id, name]) => <button key={id} type="button" className="chip" aria-pressed={kind === id} onClick={() => { setKind(id); setCategory(null); setError(''); }}>{name}</button>)}
      </header>

      <div className={`big${text.length > 8 ? ' long' : ''}${amount ? '' : ' none'}`} aria-live="polite" data-testid="amount">{text}</div>

      {kind === 'EXPENSE' && !amount && !!favourites.data?.length && (
        <div role="group" aria-label="Favourites" className="chips scroll">
          {favourites.data.map((f) => (
            <button key={f.id} type="button" className="chip small" disabled={busy}
              onClick={() => send({ type: 'EXPENSE', amountPaise: f.amountPaise, accountId: f.accountId, categoryId: f.categoryId, note: f.name }, `${f.name} ${rupees(f.amountPaise)} saved`, f.accountId)}>
              {f.name} {rupees(f.amountPaise)}
            </button>
          ))}
        </div>
      )}

      {kind === 'EXPENSE' && <CategoryStrip items={expense} value={category} onChange={(c) => { setCategory(c); setError(''); }} />}
      {kind === 'INCOME' && <Chips label="Where it came from" items={income} value={category} onChange={(c) => { setCategory(c); setError(''); }} />}
      {kind === 'TRANSFER_OUT' && <div className="soft">From</div>}
      <Chips label={kind === 'TRANSFER_OUT' ? 'From account' : 'Account'} small items={accountList} value={account} onChange={(a) => { setAccount(a); setError(''); }} />
      {kind === 'TRANSFER_OUT' && <>
        <div className="soft">To</div>
        <Chips label="To account" small items={accountList.filter((a) => a.id !== account)} value={to} onChange={(a) => { setTo(a); setError(''); }} />
      </>}

      {more ? (
        <div className="stack">
          <Box label="Note" value={note} onChange={setNote} maxLength={200} placeholder="What was it?" />
          <DateBox label="Date" max={indiaToday()} value={date || indiaToday()} onChange={setDate} />
          {kind === 'EXPENSE' && <Switch on={favourite} onChange={setFavourite} title="Save as a favourite" detail="Next time, one tap adds it" />}
        </div>
      ) : <button type="button" className="link" style={{ alignSelf: 'flex-start' }} onClick={() => setMore(true)}>Add a note or change the date</button>}

      <div className="glass pad-dock">
        {error && <p className="error" role="alert">{error}</p>}
        <div className="pad">
          {KEYS.map((k) => <button key={k} type="button" aria-label={k === 'back' ? 'Delete last digit' : k === '.' ? 'Point' : k} onClick={() => { setAmount((a) => press(a, k)); setError(''); }}>{k === 'back' ? <Icon name="line-back" /> : k}</button>)}
        </div>
        <button type="button" className="wide" disabled={busy} onClick={save}>Save {what}</button>
      </div>
    </div>
  );
}
