import { useQuery } from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import { Link } from 'react-router';
import { Icon } from '../../components/Icon';
import { Amt, BackHeader, message, Switch, useToast, Wait } from '../../components/ui';
import { api, queries, refreshAll, type SmsSetup } from '../../lib/api';
import { useBackup } from '../../lib/backup';
import { useAccounts } from '../../lib/data';
import { dayName, dayOf, indiaToday } from '../../lib/dates';
import { rupees } from '../../lib/money';
import { notifyOff, notifyState, type NotifyState } from '../../lib/push';
import { useSetup } from '../../lib/setup';
import { canResize, isSmall, setSmall } from '../../lib/size';
import { useSettings } from './DailyLimit';
import { useFavourites } from './Favourites';
import { Go, Part } from './pieces';
import { useRules } from './Shops';

/** Short on purpose: each row says what is set now, and opens its own page. */
export function Settings() {
  const settings = useSettings();
  const accounts = useAccounts();
  const favourites = useFavourites();
  const rules = useRules();
  const backup = useBackup();
  const setup = useSetup();
  const sms = useQuery({ queryKey: ['sms-setup'], queryFn: () => api<SmsSetup>('/sms/setup') });
  const health = useQuery({ queryKey: ['health'], queryFn: () => api<{ status: string }>('/health').then((h) => h.status).catch(() => 'DOWN'), refetchInterval: 30_000 });
  const [notify, setNotify] = useState<NotifyState>();
  const toast = useToast();
  useEffect(() => { void notifyState().then(setNotify); }, []);

  const logOut = async () => {
    try {
      await notifyOff().catch(() => {});
      await api('/auth/logout', 'POST');
      queries.setQueryData(['me'], null);
    } catch (e) {
      toast({ text: message(e) });
    }
  };

  if (!settings.data || !accounts.data) return <div className="screen"><BackHeader title="Settings" /><Wait error={settings.error ?? accounts.error} retry={() => void refreshAll()} /></div>;
  const limit = settings.data.dailyLimitPaise, open = setup.data?.filter((s) => !s.done && !s.skipped) ?? [];
  return (
    <div className="screen">
      <BackHeader title="Settings" />
      {open.length > 0 && <Link to="/setup" className="glass check">
        <span className="badge">{open.length}</span>
        <span className="grow"><span className="block label">Finish the setup</span><span className="block soft">{open.length} of {setup.data!.length} steps are open</span></span>
        <Icon name="line-chevron" />
      </Link>}
      <Part title="Money">
        <div className="glass list">
          <Go to="/settings/limit" name="Daily limit" now={limit === null ? 'Not set' : <Amt>{rupees(limit)}</Amt>} />
          <Go to="/settings/accounts" name="Accounts" now={accounts.data.filter((a) => a.active).length} />
          <Go to="/settings/categories" name="Categories and income" />
          <Go to="/settings/favourites" name="Favourites" now={favourites.data?.length} />
          <Go to="/settings/shops" name="Shops I know" now={rules.data?.length} />
        </div>
      </Part>
      <Part title="Payments by themselves">
        <div className="glass list">
          <Go to="/settings/bank-sms" name="Bank SMS" now={sms.data && (sms.data.lastUsedAt ? 'On' : 'Not set up')} />
          <Go to="/settings/import" name="Import a file or note" />
        </div>
      </Part>
      <Part title="This phone">
        {canResize() && <Size />}
        <div className="glass list"><Go to="/settings/notifications" name="Notifications" now={notify === 'ON' ? 'On' : notify && 'Off'} /></div>
      </Part>
      <Part title="Safety">
        <div className="glass list">
          <Go to="/settings/safety" name="Password and logins" />
          <Go to="/settings/backup" name="Backup" now={backup.data && (backup.data.last ? dayName(dayOf(backup.data.last.at), indiaToday()) : 'None yet')} />
          <Go to="/settings/reset" name="Reset my data" />
        </div>
      </Part>
      <div className="glass list">
        <div><span className="soft">Server</span><span className="label" data-testid="health">{health.data === 'UP' ? 'Working' : health.data ? 'Not answering' : 'Checking'}</span></div>
        <button type="button" className="label loss" onClick={logOut}>Log out</button>
      </div>
    </div>
  );
}

function Size() {
  const [small, set] = useState(isSmall);
  return <Switch on={small} title="Smaller text and cards" detail="Fits more on the screen. Only on this phone." onChange={(on) => { setSmall(on); set(on); }} />;
}
