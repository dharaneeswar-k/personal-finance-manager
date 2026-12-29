import { useEffect, useState } from 'react';
import { BackHeader, message, Switch, useToast } from '../../components/ui';
import { refreshAll } from '../../lib/api';
import { notifyOff, notifyOn, notifyState, type NotifyState } from '../../lib/push';

export function useNotify() {
  const [state, setState] = useState<NotifyState>();
  const [busy, setBusy] = useState(false);
  const toast = useToast();
  useEffect(() => { void notifyState().then(setState); }, []);
  const change = async (on: boolean) => {
    if (busy || state === 'BLOCKED') return;
    setBusy(true);
    try {
      await (on ? notifyOn() : notifyOff());
      toast({ text: on ? 'Notifications are on' : 'Notifications are off' });
    } catch (e) {
      toast({ text: message(e) });
    }
    setState(await notifyState());
    void refreshAll();
    setBusy(false);
  };
  return { state, change };
}

/** Off until he turns it on. On an iPhone it exists only in the installed app. */
export function NotifySwitch() {
  const { state, change } = useNotify();
  if (!state) return null;
  return state === 'NONE'
    ? <div className="glass empty"><div className="label">Put the app on your Home Screen first</div><p className="soft">In Safari tap Share, then Add to Home Screen. Open it from there and turn them on here.</p></div>
    : <Switch on={state === 'ON'} title="Tell me on this phone" detail={state === 'BLOCKED' ? 'Blocked. Allow it in your phone settings first.' : 'Bills, budgets and unusual spending. No amounts on the lock screen.'} onChange={(on) => void change(on)} />;
}

export const NotifyPage = () => <div className="screen"><BackHeader title="Notifications" /><NotifySwitch /></div>;
