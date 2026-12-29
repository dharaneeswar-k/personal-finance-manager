import { useQuery } from '@tanstack/react-query';
import { BackHeader, DayBox, Switch, useHide, Wait } from '../../components/ui';
import { api, type Settings } from '../../lib/api';
import { POT } from '../../lib/pot';
import { MoneyForm, useQuickSave } from './pieces';

export const useSettings = () => useQuery({ queryKey: ['settings'], queryFn: () => api<Settings>('/settings') });

export function DailyLimit() {
  const settings = useSettings();
  const save = useQuickSave();
  const { hidden } = useHide();
  if (!settings.data) return <div className="screen"><BackHeader title="Daily limit" /><Wait error={settings.error} retry={() => settings.refetch()} /></div>;
  const s = settings.data;
  return (
    <div className="screen">
      <BackHeader title="Daily limit" />
      <section className="stack">
        <MoneyForm label="What you can spend in a day" start={s.dailyLimitPaise} button="Save limit" hidden={hidden}
          onSave={(p) => save('/daily-limit', 'PUT', { amountPaise: p }, 'Daily limit saved')} />
        <p className="soft">A new limit starts today. Earlier days keep their old limit.</p>
        <Switch on={s.overspendUsesUndiyal} title={`Overspending takes from the ${POT}`} detail="Off: an overspent day takes nothing"
          onChange={(on) => save('/settings', 'PATCH', { overspendUsesUndiyal: on }, 'Saved')} />
        <DayBox label="My month starts on the" value={s.monthStartDay} onChange={(day) => save('/settings', 'PATCH', { monthStartDay: day }, 'Saved')} />
      </section>
    </div>
  );
}
