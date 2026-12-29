import { useState } from 'react';
import { Amt, BackHeader, Box, Chips, useHide, Wait } from '../../components/ui';
import type { Account } from '../../lib/api';
import { useAccounts } from '../../lib/data';
import { rupees } from '../../lib/money';
import { MoneyForm, useQuickSave, type Save } from './pieces';

export function Accounts() {
  const accounts = useAccounts();
  const save = useQuickSave();
  if (!accounts.data) return <div className="screen"><BackHeader title="Accounts" /><Wait error={accounts.error} retry={() => accounts.refetch()} /></div>;
  return (
    <div className="screen">
      <BackHeader title="Accounts" />
      <section className="stack">
        <p className="soft">Tap one to set what is in it now, or to hide it.</p>
        <div className="glass list">{accounts.data.map((a) => <AccountRow key={a.id} account={a} save={save} />)}</div>
        <AddAccount save={save} />
      </section>
    </div>
  );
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
      <MoneyForm label="What is in it now" start={a.balancePaise} button="Save balance" hidden={hidden} minus onSave={(p) => save(`/accounts/${a.id}`, 'PATCH', { balancePaise: p }, 'Balance saved')} />
      {a.bankSms && <Box label="Last digits of the account number" value={digits} onChange={(v) => setDigits(v.replace(/\D/g, ''))} maxLength={6} placeholder="Comes from the first bank SMS" />}
      {digits !== (a.lastDigits ?? '') && <button type="button" className="link" onClick={() => save(`/accounts/${a.id}`, 'PATCH', { lastDigits: digits }, 'Digits saved')}>Save digits</button>}
      {!!off && <>
        <p className="soft">Your bank's last SMS shows <Amt>{rupees(Math.abs(off))}</Amt> {off > 0 ? 'more' : 'less'} than this app counted.</p>
        <button type="button" className="link" onClick={() => save(`/accounts/${a.id}`, 'PATCH', { balancePaise: a.balancePaise + off }, 'Balance now matches your bank')}>Match my bank</button>
      </>}
      <button type="button" className={`link${a.active ? ' danger' : ''}`} onClick={() => save(`/accounts/${a.id}`, 'PATCH', { active: !a.active }, a.active ? 'Account hidden' : 'Account is back')}>{a.active ? 'Hide this account' : 'Use this account again'}</button>
    </div>
  ) : (
    <button type="button" onClick={() => setOpen(true)}><span className="cut"><span className="block label cut">{a.name}{!a.active && <span className="soft"> (hidden)</span>}</span>{!!off && <span className="block soft">Not the same as your bank</span>}</span><Amt className="list-amount">{rupees(a.balancePaise)}</Amt></button>
  );
}

const TYPES = [{ id: 'BANK', name: 'Bank' }, { id: 'CASH', name: 'Cash' }, { id: 'CARD', name: 'Credit card' }, { id: 'WALLET', name: 'Wallet' }];

export function AddAccount({ save }: { save: Save }) {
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
