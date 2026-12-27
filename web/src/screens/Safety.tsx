import { useQuery } from '@tanstack/react-query';
import { BackHeader, useSave, Problem, Wait } from '../components/ui';
import { api } from '../lib/api';
import { dayName, dayOf, indiaToday } from '../lib/dates';
import { addPasskey, canUsePasskey } from '../lib/passkey';

type SafetyData = {
  devices: { id: string; name: string; since: string; lastUsed: string; current: boolean }[];
  passkeys: { id: string; name: string; since: string; lastUsed: string }[];
  backup: { at: string; offSite: boolean } | null;
};

/** Who can get in, and whether his data is safe if the server is lost. */
export function Safety() {
  const safety = useQuery({ queryKey: ['safety'], queryFn: () => api<SafetyData>('/safety'), staleTime: 0 });
  const { busy, error, save } = useSave();
  if (!safety.data) return <div className="screen"><BackHeader title="Passkey, logins, backup" /><Wait error={safety.error} retry={() => safety.refetch()} /></div>;
  const { devices, passkeys, backup } = safety.data;
  const today = indiaToday();
  const on = (at: string) => dayName(dayOf(at), today);
  const here = devices.find((d) => d.current)?.name.split(',')[0] ?? 'This device';
  return (
    <div className="screen">
      <BackHeader title="Passkey, logins, backup" />
      <section className="stack">
        <h2 className="title">Passkeys</h2>
        <p className="soft">Log in with your face or fingerprint. Your password keeps working.</p>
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
      <section className="stack">
        <h2 className="title">Backup</h2>
        <div className="glass thing">
          <div className="label">{backup ? `Last backup ${on(backup.at)}` : 'No backup yet'}</div>
          <p className="soft under">{!backup ? 'The server makes one every night when it is set up. The guide shows how.' : backup.offSite ? 'There is a copy outside this server too.' : 'Only on this server. Set up a second place, the guide shows how.'}</p>
        </div>
      </section>
    </div>
  );
}
