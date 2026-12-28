import { useQuery } from '@tanstack/react-query';
import { useEffect, useState, type ReactNode } from 'react';
import { Link } from 'react-router';
import { Icon } from '../components/Icon';
import { Amt, BackHeader, Box, Chips, message, Switch, useHide, useToast, Wait } from '../components/ui';
import { api, queries, refreshAll, type Account, type Category, type Favourite, type Rule, type Settings as SettingsData } from '../lib/api';
import { useAccounts, useCategories } from '../lib/data';
import { rupees, toInput, toPaise } from '../lib/money';
import { notifyOff, notifyOn, notifyState, type NotifyState } from '../lib/push';
import { useLearning } from '../lib/report';
import { canResize, isSmall, setSmall } from '../lib/size';
import { POT } from '../lib/pot';

export function Settings() {
  const settings = useQuery({ queryKey: ['settings'], queryFn: () => api<SettingsData>('/settings') });
  const accounts = useAccounts();
  const categories = useCategories();
  const favourites = useQuery({ queryKey: ['favourites'], queryFn: () => api<Favourite[]>('/favourites') });
  const rules = useQuery({ queryKey: ['rules'], queryFn: () => api<Rule[]>('/rules') });
  const health = useQuery({ queryKey: ['health'], queryFn: () => api<{ status: string }>('/health').then((h) => h.status).catch(() => 'DOWN'), refetchInterval: 30_000 });
  const toast = useToast();
  const { hidden } = useHide();

  const save = async (path: string, method: string, body: unknown, done: string) => {
    try {
      await api(path, method, body);
      await refreshAll();
      toast({ text: done });
      return true;
    } catch (e) {
      toast({ text: message(e) });
      return false;
    }
  };
  const logOut = async () => {
    try {
      await notifyOff().catch(() => {});
      await api('/auth/logout', 'POST');
      queries.setQueryData(['me'], null);
    } catch (e) {
      toast({ text: message(e) });
    }
  };

  if (!settings.data || !accounts.data || !categories.data || !favourites.data || !rules.data) {
    return <div className="screen"><BackHeader title="Settings" /><Wait error={settings.error ?? accounts.error ?? categories.error ?? favourites.error ?? rules.error} retry={refreshAll} /></div>;
  }
  const s = settings.data;
  return (
    <div className="screen">
      <BackHeader title="Settings" />
      <Part title="Daily limit">
        <MoneyForm label="What you can spend in a day" start={s.dailyLimitPaise} button="Save limit" hidden={hidden}
          onSave={(p) => save('/daily-limit', 'PUT', { amountPaise: p }, 'Daily limit saved')} />
        <p className="soft">A new limit starts today. Earlier days keep their old limit.</p>
        <Switch on={s.overspendUsesUndiyal} title={`Overspending takes from the ${POT}`} detail="Off: an overspent day takes nothing"
          onChange={(on) => save('/settings', 'PATCH', { overspendUsesUndiyal: on }, 'Saved')} />
        <label className="glass box line"><span className="soft">My month starts on day</span>
          <select value={s.monthStartDay} onChange={(e) => save('/settings', 'PATCH', { monthStartDay: Number(e.target.value) }, 'Saved')}>{Array.from({ length: 31 }, (_, i) => <option key={i} value={i + 1}>{i + 1}</option>)}</select>
        </label>
      </Part>
      <Part title="Accounts">
        <div className="glass list">{accounts.data.map((a) => <AccountRow key={a.id} account={a} save={save} />)}</div>
        <AddAccount save={save} />
      </Part>
      <Part title="Your data">
        <div className="glass list">
          <Link to="/settings/bank-sms" className="label"><span>Set up bank SMS</span><Icon name="line-chevron" /></Link>
          <Link to="/settings/import" className="label"><span>Import a statement, sheet or note</span><Icon name="line-chevron" /></Link>
          <a href="/api/export.xlsx" download className="label"><span>Export to Excel</span><Icon name="line-chevron" /></a>
          <a href="/api/export.csv" download className="label"><span>Export to CSV</span><Icon name="line-chevron" /></a>
          <Link to="/settings/safety" className="label"><span>Passkey, logins and backup</span><Icon name="line-chevron" /></Link>
        </div>
      </Part>
      {canResize() && <Size />}
      <Notify />
      <Part title="Categories">
        <p className="soft">Tap one to change it. "Daily" means it counts in your daily limit.</p>
        <CategoryList kind="EXPENSE" items={categories.data} save={save} />
      </Part>
      <Part title="Income sources"><CategoryList kind="INCOME" items={categories.data} save={save} /></Part>
      {favourites.data.length > 0 && <Part title="Favourites">
        <div className="glass list">{favourites.data.map((f) => (
          <div key={f.id}><span className="label cut">{f.name} <Amt>{rupees(f.amountPaise)}</Amt></span><button type="button" className="link danger" aria-label={`Remove ${f.name}`} onClick={() => save(`/favourites/${f.id}`, 'DELETE', undefined, 'Favourite removed')}>Remove</button></div>
        ))}</div>
      </Part>}
      <Learning />
      {rules.data.length > 0 && <Part title="Shops I know">
        <p className="soft">Payments to these are sorted by themselves.</p>
        <div className="glass list">{rules.data.map((r) => (
          <div key={r.id}><span className="cut"><span className="block label cut">{r.shop}</span><span className="block soft">{r.category}</span></span><button type="button" className="link danger" aria-label={`Forget ${r.shop}`} onClick={() => save(`/rules/${r.id}`, 'DELETE', undefined, 'I will ask again next time')}>Forget</button></div>
        ))}</div>
      </Part>}
      <div className="glass list">
        <div><span className="soft">Server</span><span className="label" data-testid="health">{health.data === 'UP' ? 'Working' : health.data ? 'Not answering' : 'Checking'}</span></div>
        <button type="button" className="label loss" onClick={logOut}>Log out</button>
      </div>
    </div>
  );
}

function Size() {
  const [small, set] = useState(isSmall);
  return <Part title="Screen"><Switch on={small} title="Smaller text and cards" detail="Fits more on the screen. Only on this phone." onChange={(on) => { setSmall(on); set(on); }} /></Part>;
}

/** Off until he turns it on. On an iPhone it exists only in the installed app. */
function Notify() {
  const [state, setState] = useState<NotifyState>();
  const [busy, setBusy] = useState(false);
  const toast = useToast();
  useEffect(() => { void notifyState().then(setState); }, []);
  if (!state) return null;
  const change = async (on: boolean) => {
    setBusy(true);
    try {
      await (on ? notifyOn() : notifyOff());
      toast({ text: on ? 'Notifications are on' : 'Notifications are off' });
    } catch (e) {
      toast({ text: message(e) });
    }
    setState(await notifyState());
    setBusy(false);
  };
  return (
    <Part title="Notifications">
      {state === 'NONE' ? <div className="glass empty"><div className="label">Put the app on your Home Screen first</div><p className="soft">In Safari tap Share, then Add to Home Screen. Open it from there and turn them on here.</p></div>
        : <Switch on={state === 'ON'} title="Tell me on this phone" detail={state === 'BLOCKED' ? 'Blocked. Allow it in your phone settings first.' : 'Bills, budgets and unusual spending. No amounts on the lock screen.'} onChange={(on) => { if (!busy && state !== 'BLOCKED') void change(on); }} />}
    </Part>
  );
}

/** Says how much is missing before the model may guess. It never looks smart before it is measured. */
function Learning() {
  const { data: l } = useLearning();
  if (!l) return null;
  const missing = Math.max(0, l.needed - l.checked);
  return (
    <Part title="Learning your shops">
      <div className="glass thing">
        <span className="between label"><span>{l.on ? 'On' : 'Off for now'}</span><span>{Math.min(l.checked, l.needed)} of {l.needed}</span></span>
        <span className="thing-bar"><span style={{ width: `${Math.min(100, (l.checked / l.needed) * 100)}%`, background: '#6A44D6' }} /></span>
        <p className="soft under">{l.on ? 'It sorts shops I have no rule for, when it is sure.'
          : missing ? `It needs ${missing} more payments that you sorted. Until then I use simple rules and ask you.`
            : l.fullCategories < l.neededCategories ? `It needs ${l.neededEach} payments each in ${l.neededCategories} categories. You have ${l.fullCategories}.`
              : 'There is enough to learn from. The README shows the one command that trains it.'}</p>
      </div>
    </Part>
  );
}

type Save = (path: string, method: string, body: unknown, done: string) => Promise<boolean>;

const Part = ({ title, children }: { title: string; children: ReactNode }) => <section className="stack"><h2 className="title">{title}</h2>{children}</section>;

function MoneyForm({ label, start, button, onSave, hidden, minus }: { label: string; start: number | null; button: string; onSave: (paise: number) => Promise<boolean>; hidden: boolean; minus?: boolean }) {
  const [text, setText] = useState<string | null>(null);
  const value = text ?? (start === null || hidden ? '' : toInput(start));
  const paise = toPaise(value);
  const ok = text !== null && paise !== null && (minus || paise >= 0) && paise !== start;
  return <>
    <Box money label={label} value={value} onChange={setText} placeholder={hidden ? 'Hidden' : '0'} />
    {ok && <button type="button" className="wide" onClick={async () => { if (await onSave(paise)) setText(null); }}>{button}</button>}
  </>;
}

function AccountRow({ account: a, save }: { account: Account; save: Save }) {
  const [open, setOpen] = useState(false);
  const [name, setName] = useState(a.name);
  const [digits, setDigits] = useState(a.lastDigits ?? '');
  const { hidden } = useHide();
  const off = a.bankOffPaise;
  return open ? (
    <div style={{ display: 'grid' }}>
      <div className="row"><span className="label cut">{a.name}</span><button type="button" className="link" onClick={() => setOpen(false)}>Close</button></div>
      <Box label="Name" value={name} onChange={setName} maxLength={40} />
      {name.trim() && name !== a.name && <button type="button" className="link" onClick={() => save(`/accounts/${a.id}`, 'PATCH', { name }, 'Name saved')}>Save name</button>}
      <MoneyForm label="Balance before your first entry here" start={a.openingBalancePaise} button="Save balance" hidden={hidden} minus onSave={(p) => save(`/accounts/${a.id}`, 'PATCH', { openingBalancePaise: p }, 'Balance saved')} />
      {a.bankSms && <Box label="Last digits of the account number" value={digits} onChange={(v) => setDigits(v.replace(/\D/g, ''))} maxLength={6} placeholder="Comes from the first bank SMS" />}
      {digits !== (a.lastDigits ?? '') && <button type="button" className="link" onClick={() => save(`/accounts/${a.id}`, 'PATCH', { lastDigits: digits }, 'Digits saved')}>Save digits</button>}
      {!!off && <>
        <p className="soft">Your bank's last SMS shows <Amt>{rupees(Math.abs(off))}</Amt> {off > 0 ? 'more' : 'less'} than this app counted.</p>
        <button type="button" className="link" onClick={() => save(`/accounts/${a.id}`, 'PATCH', { openingBalancePaise: a.openingBalancePaise + off }, 'Balance now matches your bank')}>Match my bank</button>
      </>}
      <button type="button" className={`link${a.active ? ' danger' : ''}`} onClick={() => save(`/accounts/${a.id}`, 'PATCH', { active: !a.active }, a.active ? 'Account hidden' : 'Account is back')}>{a.active ? 'Hide this account' : 'Use this account again'}</button>
    </div>
  ) : (
    <button type="button" onClick={() => setOpen(true)}><span className="cut"><span className="block label cut">{a.name}{!a.active && <span className="soft"> (hidden)</span>}</span>{!!off && <span className="block soft">Not the same as your bank</span>}</span><Amt className="list-amount">{rupees(a.balancePaise)}</Amt></button>
  );
}

const TYPES = [{ id: 'BANK', name: 'Bank' }, { id: 'CASH', name: 'Cash' }, { id: 'CARD', name: 'Credit card' }, { id: 'WALLET', name: 'Wallet' }];

function AddAccount({ save }: { save: Save }) {
  const [open, setOpen] = useState(false);
  const [name, setName] = useState('');
  const [type, setType] = useState('BANK');
  if (!open) return <button type="button" className="link" onClick={() => setOpen(true)}>Add an account</button>;
  return <>
    <Box label="Account name" value={name} onChange={setName} maxLength={40} />
    <Chips label="Kind of account" small items={TYPES} value={type} onChange={setType} />
    <button type="button" className="wide" disabled={!name.trim()} onClick={async () => { if (await save('/accounts', 'POST', { name, type, openingBalancePaise: 0 }, 'Account added')) { setOpen(false); setName(''); } }}>Add account</button>
  </>;
}

function CategoryList({ kind, items, save }: { kind: Category['kind']; items: Category[]; save: Save }) {
  const [adding, setAdding] = useState<string | null>(null);
  return <>
    <div className="glass list">{items.filter((c) => c.kind === kind).map((c) => <CategoryRow key={c.id} category={c} save={save} />)}</div>
    {adding === null ? <button type="button" className="link" onClick={() => setAdding('')}>{kind === 'EXPENSE' ? 'Add a category' : 'Add an income source'}</button> : <>
      <Box label="Name" value={adding} onChange={setAdding} maxLength={30} />
      <button type="button" className="wide" disabled={!adding.trim()} onClick={async () => { if (await save('/categories', 'POST', { name: adding, kind }, 'Added')) setAdding(null); }}>Add</button>
    </>}
  </>;
}

function CategoryRow({ category: c, save }: { category: Category; save: Save }) {
  const [open, setOpen] = useState(false);
  const [name, setName] = useState(c.name);
  const change = (body: object, done: string) => save(`/categories/${c.id}`, 'PATCH', body, done);
  if (!open) {
    return <button type="button" onClick={() => setOpen(true)}><span className="label cut">{c.name}</span><span className="soft">{!c.active ? 'Removed' : c.kind === 'EXPENSE' && c.countsInDailyLimit ? 'Daily' : ''}</span></button>;
  }
  return (
    <div style={{ display: 'grid' }}>
      <div className="row"><span className="label cut">{c.name}</span><button type="button" className="link" onClick={() => setOpen(false)}>Close</button></div>
      <Box label="Name" value={name} onChange={setName} maxLength={30} />
      {name.trim() && name !== c.name && <button type="button" className="link" onClick={() => change({ name }, 'Name saved')}>Save name</button>}
      {c.kind === 'EXPENSE' && <Switch on={c.countsInDailyLimit} title="Counts in my daily limit" detail={`Changes your ${POT} for old days too`} onChange={(on) => change({ countsInDailyLimit: on }, 'Saved')} />}
      <button type="button" className={`link${c.active ? ' danger' : ''}`} onClick={() => change({ active: !c.active }, c.active ? 'Removed. Old entries keep it.' : 'It is back')}>{c.active ? 'Remove' : 'Use it again'}</button>
    </div>
  );
}
