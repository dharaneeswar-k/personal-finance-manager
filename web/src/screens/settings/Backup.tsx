import { useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { Icon } from '../../components/Icon';
import { BackHeader, Box, message, Problem, useSave, useToast, Wait } from '../../components/ui';
import { refreshAll, send } from '../../lib/api';
import { bothOf, canShare, download, makeBackup, share, useBackup, type BackupMade, type Look } from '../../lib/backup';
import { dayMonth, dayName, dayOf, fullDay, indiaToday, timeIn } from '../../lib/dates';
import { Part } from './pieces';

export const when = (at: string) => `${dayName(dayOf(at), indiaToday())}, ${timeIn(at)}`;
const WHERE: Record<BackupMade['kind'], string> = { HAND: 'You saved it yourself.', NIGHTLY: 'In your Google Drive.', SERVER: 'Made by the server.' };

/** One locked file with everything in it. He can make it, have it made every night, and put it back. */
export function Backup() {
  const backup = useBackup();
  if (!backup.data) return <div className="screen"><BackHeader title="Backup" /><Wait error={backup.error} retry={() => backup.refetch()} /></div>;
  const { last, nightlySince, lastNightly, databaseEndsOn, entries } = backup.data;
  return (
    <div className="screen">
      <BackHeader title="Backup" />
      <div className="glass empty">
        <div className="label">{last ? `Last backup: ${when(last.at)}` : 'No backup yet'}</div>
        <p className="soft">{last ? WHERE[last.kind] : 'If the server is lost, your entries are lost too. A backup brings them back.'}</p>
      </div>
      {databaseEndsOn && <Link to="/settings/backup/move" className="glass check pic-row">
        <Icon name="calendar" />
        <span className="grow"><span className="block label">Your free database ends on {dayMonth(databaseEndsOn)}</span><span className="block soft">Move to one that stays, also free</span></span>
        <Icon name="line-chevron" />
      </Link>}
      <Make />
      <Part title="Every night by itself">
        <div className="glass list"><Link to="/settings/backup/nightly" className="pic-row">
          <Icon name="night" />
          <span className="grow"><span className="block label">Into my Google Drive</span><span className="block soft">{!nightlySince ? 'Not set up. It takes 5 minutes, on a laptop.' : lastNightly ? `On. The last one: ${when(lastNightly.at)}` : 'The script did not run yet'}</span></span>
          <Icon name="line-chevron" />
        </Link></div>
      </Part>
      <PutBack />
      <Part title="In Excel">
        <p className="soft">{entries} {entries === 1 ? 'entry' : 'entries'} you can read and count with. These files are not locked, and only a backup can be put back.</p>
        <div className="glass list">
          <a href="/api/export.xlsx" download className="label"><span>Export to Excel</span><Icon name="line-chevron" /></a>
          <a href="/api/export.csv" download className="label"><span>Export to CSV</span><Icon name="line-chevron" /></a>
        </div>
      </Part>
    </div>
  );
}

function Make() {
  const [password, setPassword] = useState('');
  const [file, setFile] = useState<File | null>(null);
  const toast = useToast();
  const { busy, error, setError, save } = useSave();
  const make = () => {
    if (!password) return setError('Type your password.');
    return save(async () => { setFile(await makeBackup(password)); }, 'Your backup is ready', { after: () => setPassword('') });
  };
  const keep = async () => {
    try {
      if (!canShare(file!)) download(file!);
      else if (!await share(file!)) return;
      toast({ text: 'Keep this file somewhere safe' });
    } catch (e) {
      setError(message(e));
    }
  };
  return (
    <Part title="Make one now">
      {file ? <>
        <p className="soft">{file.name}, {Math.ceil(file.size / 1024)} KB. Only your password opens it, so you can keep it in Drive, iCloud or an email to yourself.</p>
        <Problem text={error} />
        <button type="button" className="wide" onClick={() => void keep()}>Save the file</button>
        {canShare(file) && <button type="button" className="link" onClick={() => download(file)}>Download it instead</button>}
      </> : <form className="stack" onSubmit={(e) => { e.preventDefault(); void make(); }}>
        <p className="soft">Everything in this app in one file, locked with your password.</p>
        <Box label="Your password" type="password" autoComplete="current-password" value={password} onChange={(v) => { setPassword(v); setError(''); }} />
        <Problem text={error} />
        <button type="submit" className="wide" disabled={busy}>{busy ? 'Making it…' : 'Make a backup'}</button>
      </form>}
    </Part>
  );
}

function PutBack() {
  const picker = useRef<HTMLInputElement>(null);
  const navigate = useNavigate();
  const [file, setFile] = useState<File | null>(null);
  const [password, setPassword] = useState('');
  const [look, setLook] = useState<Look | null>(null);
  const [reading, setReading] = useState(false);
  const { busy, error, setError, save } = useSave();
  const open = async () => {
    if (!password) return setError('Type the password.');
    setReading(true);
    setError('');
    try {
      setLook(await send<Look>('/backup/look', bothOf(file!, password)));
    } catch (e) {
      setError(message(e));
    } finally {
      setReading(false);
    }
  };
  const stop = () => { setFile(null); setLook(null); setPassword(''); setError(''); };
  const put = () => save(() => send('/backup/put-back', bothOf(file!, password)), 'Your backup is back', { after: () => { void refreshAll(); navigate('/'); } });
  return (
    <Part title="Put a backup back">
      {/* No "accept": an iPhone does not know this kind of file and would grey it out. */}
      <input ref={picker} type="file" hidden aria-label="Backup file" onChange={(e) => { const f = e.target.files?.[0]; e.target.value = ''; if (f) { stop(); setFile(f); } }} />
      {!file ? <>
        <p className="soft">For a new server, or when something went badly wrong. You see what is in the file first.</p>
        <button type="button" className="chip" onClick={() => picker.current?.click()}>Choose a backup file</button>
      </> : !look ? <form className="stack" onSubmit={(e) => { e.preventDefault(); void open(); }}>
        <p className="soft cut">{file.name}</p>
        <Box label="The password you had then" type="password" autoComplete="off" value={password} onChange={(v) => { setPassword(v); setError(''); }} />
        <Problem text={error} />
        <button type="submit" className="wide" disabled={reading}>{reading ? 'Opening it…' : 'Open it'}</button>
        <button type="button" className="link" onClick={stop}>Not now</button>
      </form> : <>
        <div className="glass empty">
          <div className="label">{look.entries} {look.entries === 1 ? 'entry' : 'entries'}{look.lastDay && `, the last on ${dayMonth(look.lastDay)}`}</div>
          <p className="soft">Made on {fullDay(dayOf(look.madeAt))}, {timeIn(look.madeAt)}.</p>
        </div>
        <p className="soft">{look.entriesNow > 0 ? <>This replaces everything you have now, also your <strong>{look.entriesNow} {look.entriesNow === 1 ? 'entry' : 'entries'}</strong>. Make a backup of now first if you are not sure.</> : 'The app is empty now, so nothing gets lost.'}</p>
        <Problem text={error} />
        <button type="button" className="wide" disabled={busy} onClick={put}>{busy ? 'Putting it back…' : 'Replace everything with this'}</button>
        <button type="button" className="link" onClick={stop}>Not now</button>
      </>}
    </Part>
  );
}
