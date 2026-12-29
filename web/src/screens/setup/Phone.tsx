import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router';
import { Problem, useSave } from '../../components/ui';
import { api, type SmsSetup } from '../../lib/api';
import { addPasskey, canUsePasskey } from '../../lib/passkey';
import { NotifySwitch } from '../settings/Notify';
import { useSetup, type StepName } from '../../lib/setup';
import type { StepProps } from './Setup';

const useIsDone = (step: StepName) => !!useSetup().data?.find((s) => s.step === step)?.done;
const Go = ({ next }: StepProps) => <button type="button" className="wide" onClick={next}>Go on</button>;

export function FaceStep({ next }: StepProps) {
  const done = useIsDone('FACE');
  const { busy, error, save } = useSave();
  const name = /iPhone/.test(navigator.userAgent) ? 'iPhone' : /iPad/.test(navigator.userAgent) ? 'iPad' : /Android/.test(navigator.userAgent) ? 'Android' : 'This computer';
  return (
    <div className="stack">
      <p>{done ? 'It is set up. Next time tap "Use Face ID or a passkey" on the login page.' : 'Use Face ID or your fingerprint to log in. Your password keeps working.'}</p>
      <Problem text={error} />
      {done ? <Go next={next} /> : canUsePasskey()
        ? <button type="button" className="wide" disabled={busy} onClick={() => save(() => addPasskey(name), 'Passkey added', { after: next })}>Turn it on</button>
        : <p className="soft">This browser can not do it. Open the app in Safari or Chrome.</p>}
    </div>
  );
}

export function NotifyStep({ next }: StepProps) {
  return (
    <div className="stack">
      <p>I tell you before a bill is due, and when something looks unusual.</p>
      <NotifySwitch />
      {useIsDone('NOTIFY') && <Go next={next} />}
    </div>
  );
}

export function SmsStep({ next }: StepProps) {
  const sms = useQuery({ queryKey: ['sms-setup'], queryFn: () => api<SmsSetup>('/sms/setup') });
  return (
    <div className="stack">
      <p>{sms.data?.lastUsedAt ? 'Your bank messages arrive. You only sort new shops.' : 'Your iPhone can send the messages of your banks to this app. It takes about 10 minutes, one time.'}</p>
      {useIsDone('SMS') ? <Go next={next} /> : <Link to="/settings/bank-sms" className="wide">Show me how</Link>}
    </div>
  );
}

export function BackupStep({ next }: StepProps) {
  return (
    <div className="stack">
      <p>One locked file with everything in it, saved by you or every night into your Google Drive.</p>
      {useIsDone('BACKUP') ? <Go next={next} /> : <Link to="/settings/backup" className="wide">Open Backup</Link>}
    </div>
  );
}
