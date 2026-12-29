import { useState } from 'react';
import { BackHeader, Box, Problem, Switch, useBack, useSave, Wait } from '../../components/ui';
import { dayMonth } from '../../lib/dates';
import { useAskFor } from '../../lib/loans';
import { rupees, toInput, toPaise } from '../../lib/money';
import { startMonth, undoMonth, usePayDay, type PayDay, type SplitPlan } from '../../lib/payday';
import { POT } from '../../lib/pot';
import { PlanRows } from './pieces';

/** In the middle of a month: the money he has now, shared by the days until the next salary. */
export function StartNow() {
  const pay = usePayDay();
  return (
    <div className="screen">
      <BackHeader title="Start with what I have" />
      {pay.data ? <Form d={pay.data} /> : <Wait error={pay.error} retry={() => pay.refetch()} />}
    </div>
  );
}

function Form({ d }: { d: PayDay }) {
  const back = useBack();
  const { busy, error, setError, save } = useSave();
  const [amount, setAmount] = useState(toInput(Math.max(0, d.balancePaise)));
  const [nextDays, setNextDays] = useState(d.nextDays);
  const paise = toPaise(amount) ?? 0;
  const plan = useAskFor<SplitPlan>(paise > 0 ? `/payday/now?amountPaise=${paise}` : null);
  const start = () => {
    if (paise <= 0) return setError('Type how much you have.');
    return save(() => startMonth({ source: 'BALANCE', amountPaise: paise, nextDays }), 'Your month has started', { undo: undoMonth, after: () => back('/payday') });
  };
  const p = plan.data;
  return (
    <>
      <div className="stack">
        <Box label="Money I can use" money value={amount} onChange={(v) => { setAmount(v); setError(''); }} />
        <p className="soft">I start with your banks and cash, without the {POT} and your goal money.</p>
      </div>
      {p && <section>
        <h2 className="title">Until {dayMonth(p.until)}</h2>
        <PlanRows plan={p} />
      </section>}
      <div className="last stack">
        <Switch on={nextDays} onChange={setNextDays} title="Keep unused money for the next days" detail={nextDays ? 'Spend less today, and tomorrow gets more' : `Off: what you do not spend goes into the ${POT}`} />
        <Problem text={error || (p && p.tooMuchPaise > 0 ? `This is ${rupees(p.tooMuchPaise)} less than what you must pay and want to save.` : '')} />
        <button type="button" className="wide" disabled={busy || !p || p.tooMuchPaise > 0} onClick={start}>Start this month</button>
      </div>
    </>
  );
}
