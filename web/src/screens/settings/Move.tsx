import { Link } from 'react-router';
import { BackHeader, Wait } from '../../components/ui';
import { useBackup } from '../../lib/backup';
import { fullDay } from '../../lib/dates';
import { Part, Steps } from './pieces';

/** From the free database that its host deletes, to a free one without an end. */
export function Move() {
  const backup = useBackup();
  if (!backup.data) return <div className="screen"><BackHeader title="Move my data" /><Wait error={backup.error} retry={() => backup.refetch()} /></div>;
  const ends = backup.data.databaseEndsOn;
  return (
    <div className="screen">
      <BackHeader title="Move my data" />
      <div className="glass empty">
        <div className="label">{ends ? `Render deletes this free database on ${fullDay(ends)}` : 'Your database has no end date'}</div>
        <p className="soft">{ends ? 'Neon has a free database without an end date. Moving takes about 10 minutes, and it is best on a laptop.' : 'You do not need to move. These steps are here if you want another place later.'}</p>
      </div>
      <Part title="How to move">
        <Steps items={[
          <><Link className="link-text" to="/settings/backup">Make a backup</Link> and save the file. Do not add entries until you are done.</>,
          <>Open <a className="link-text" href="https://neon.com" target="_blank" rel="noreferrer">neon.com</a> and sign up. The free plan needs no card.</>,
          <>Make a project. Region: Singapore, because the app runs there too.</>,
          <>Press Connect and copy the connection string. It starts with postgresql:// and has a password in it, so do not send it to anyone.</>,
          <>Open <a className="link-text" href="https://dashboard.render.com" target="_blank" rel="noreferrer">Render</a>, then this app, then Environment. Put the string into DATABASE_URL and save. Render starts the app again, wait 5 minutes.</>,
          <>Open the app. It is empty. Log in with the password in APP_PASSWORD on that same Render page.</>,
          <>Go to Settings, Backup, "Put a backup back", and choose your file. Everything is there again, also your bank SMS key.</>,
        ]} />
        <p className="soft">Did something go wrong? Put the old text back into DATABASE_URL. The old database is still there until its last day, so write that text down first.</p>
      </Part>
    </div>
  );
}
