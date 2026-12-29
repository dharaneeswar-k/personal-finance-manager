import { useState } from 'react';
import { BackHeader, Box, message, Problem, Switch, useSave, useToast, Wait } from '../../components/ui';
import { api } from '../../lib/api';
import { nightlyScript, useBackup } from '../../lib/backup';
import { when } from './Backup';
import { Part, Steps } from './pieces';

/** The script runs in his own Google account, so the copy is in a place that he owns, and this server has no key to his Drive. */
export function Nightly() {
  const backup = useBackup(true);
  const toast = useToast();
  const { busy, error, setError, save } = useSave();
  const [password, setPassword] = useState('');
  const [key, setKey] = useState<string | null>(null);
  const [awake, setAwake] = useState(false);
  if (!backup.data) return <div className="screen"><BackHeader title="Every night" /><Wait error={backup.error} retry={() => backup.refetch()} /></div>;
  const { nightlySince, lastNightly } = backup.data;
  const sleeps = window.location.hostname.endsWith('.onrender.com');
  const make = () => {
    if (!password) return setError('Type your password.');
    return save(async () => { setKey((await api<{ key: string }>('/backup/nightly', 'POST', { password })).key); }, 'Your script is ready', { after: () => setPassword('') });
  };
  const copy = async () => {
    try {
      await navigator.clipboard.writeText(nightlyScript(window.location.origin, key!, awake));
      toast({ text: 'Script copied' });
    } catch (e) {
      toast({ text: message(e) });
    }
  };
  return (
    <div className="screen">
      <BackHeader title="Every night" />
      <div className="glass empty">
        <div className="label">{lastNightly ? `Last copy: ${when(lastNightly.at)}` : nightlySince ? 'No copy came yet' : 'Not set up yet'}</div>
        <p className="soft">{lastNightly ? 'It is in your Google Drive, in the folder "Money backups".' : nightlySince ? 'Run the script once. This page sees it by itself.' : 'A small script in your own Google account saves a locked copy in your Drive every night. It works while your phone and laptop are off.'}</p>
      </div>
      <Part title="1. Get your script">
        {key ? <>
          {sleeps && <Switch on={awake} onChange={setAwake} title="Also keep the app awake" detail="It opens at once from 7 am to 11 pm. This uses about 500 of the 750 free hours a month, and all your Render apps share those." />}
          <button type="button" className="wide" onClick={() => void copy()}>Copy the script</button>
          <p className="soft">Your key is in it, so do not show it to anyone. This key can only fetch a locked backup.</p>
        </> : <form className="stack" onSubmit={(e) => { e.preventDefault(); void make(); }}>
          {nightlySince && <p className="soft">A new script stops the old one.</p>}
          <Box label="Your password" type="password" autoComplete="current-password" value={password} onChange={(v) => { setPassword(v); setError(''); }} />
          <Problem text={error} />
          <button type="submit" className="wide" disabled={busy}>{nightlySince ? 'Make a new script' : 'Make my script'}</button>
        </form>}
      </Part>
      <Part title="2. Put it into Google">
        <p className="soft">Best on your laptop. Open this page there too.</p>
        <Steps items={[
          <>Open <a className="link-text" href="https://script.google.com/home/projects/create" target="_blank" rel="noreferrer">a new Google script</a>. Use a new one, not the one for slice.</>,
          <>Delete what is in it, and paste your script. Press Save.</>,
          <>At the top choose "startBackup", then press Run.</>,
          <>Google asks for permission. Choose your account, then Advanced, then "Go to Untitled project", then Allow. It warns you because the script is your own and Google did not check it.</>,
          <>Google asks for your Drive because the script makes a folder there. It touches only that folder.</>,
        ]} />
        <p className="soft">After a minute the first copy shows at the top of this page.</p>
      </Part>
      {nightlySince && <button type="button" className="link danger" disabled={busy} onClick={() => save(() => api('/backup/nightly', 'DELETE'), 'The nightly copy is off', { after: () => setKey(null) })}>Turn it off</button>}
    </div>
  );
}
