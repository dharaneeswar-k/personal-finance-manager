import { useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { BackHeader, Box, useSave, Problem, Wait } from '../../components/ui';
import { api } from '../../lib/api';
import { dayName, dayOf, indiaToday } from '../../lib/dates';
import { addPasskey, canUsePasskey } from '../../lib/passkey';

type SafetyData = {
  devices: { id: string; name: string; since: string; lastUsed: string; current: boolean }[];
  passkeys: { id: string; name: string; since: string; lastUsed: string }[];
};

/** Who can get in. */
export function Safety() {
  const safety = useQuery({ queryKey: ['safety'], queryFn: () => api<SafetyData>('/safety'), staleTime: 0 });
  const { busy, error, save } = useSave();
  if (!safety.data) return <div className="screen"><BackHeader title="Password and logins" /><Wait error={safety.error} retry={() => safety.refetch()} /></div>;
  const { devices, passkeys } = safety.data;
  const today = indiaToday();
  const on = (at: string) => dayName(dayOf(at), today);
  const here = devices.find((d) => d.current)?.name.split(',')[0] ?? 'This device';
  return (
    <div className="screen">
      <BackHeader title="Password and logins" />
      <section className="stack">
        <h2 className="title">Face ID or fingerprint</h2>
        <p className="soft">A passkey opens the app without typing. Your password keeps working.</p>
        {passkeys.length > 0 && <div className="glass list">{passkeys.map((p) => (
          <div key={p.id}><span className="cut"><span className="block label cut">{p.name}</span><span className="block soft">Last used {on(p.lastUsed ?? p.since)}</span></span>
            <button type="button" className="link danger" aria-label={`Remove passkey ${p.name}`} disabled={busy} onClick={() => save(() => api(`/passkeys/${p.id}`, 'DELETE'), 'Passkey removed')}>Remove</button></div>
        ))}</div>}
        <Problem text={error} />
        {canUsePasskey() && <button type="button" className="wide" disabled={busy} onClick={() => save(() => addPasskey(here), 'Passkey added')}>Add a passkey for this device</button>}
      </section>
      <section className="stack">
        <h2 className="title">Where you are logged in</h2>
        <div className="glass list">{devices.map((d) => (
          <div key={d.id}><span className="cut"><span className="block label cut">{d.name}</span><span className="block soft">{d.current ? 'This device' : `Last used ${on(d.lastUsed)}`}</span></span>
            {!d.current && <button type="button" className="link danger" aria-label={`Log out ${d.name}`} disabled={busy} onClick={() => save(() => api(`/devices/${d.id}`, 'DELETE'), 'Logged out there')}>Log out</button>}</div>
        ))}</div>
        {devices.length > 2 && <button type="button" className="link" disabled={busy} onClick={() => save(() => api('/devices', 'DELETE'), 'Logged out everywhere else')}>Log out everywhere else</button>}
      </section>
      <NewPassword />
    </div>
  );
}

function NewPassword() {
  const { busy, error, setError, save } = useSave();
  const [open, setOpen] = useState(false);
  const [now, setNow] = useState(''), [next, setNext] = useState('');
  const typed = (set: (v: string) => void) => (v: string) => { set(v); setError(''); };
  const change = () => {
    if (!now) return setError('Type your password of now.');
    if (next.trim().length < 10) return setError('The new password needs 10 characters or more.');
    return save(() => api('/auth/password', 'POST', { now, next }), 'Password changed', { after: () => { setOpen(false); setNow(''); setNext(''); } });
  };
  return (
    <section className="stack">
      <h2 className="title">Password</h2>
      {!open ? <button type="button" className="chip" onClick={() => setOpen(true)}>Change my password</button> : (
        <form className="stack" onSubmit={(e) => { e.preventDefault(); void change(); }}>
          <Box label="Password now" type="password" autoComplete="current-password" value={now} onChange={typed(setNow)} />
          <Box label="New password" type="password" autoComplete="new-password" value={next} onChange={typed(setNext)} />
          <p className="soft">10 characters or more. Three words you can remember are good. Your other devices have to log in again, and new backups open with the new password.</p>
          <Problem text={error} />
          <button type="submit" className="wide" disabled={busy}>Change it</button>
          <button type="button" className="link" onClick={() => { setOpen(false); setError(''); }}>Not now</button>
        </form>
      )}
    </section>
  );
}
