import { useState } from 'react';
import { Amt, Box, Problem, useSave } from '../../components/ui';
import { api } from '../../lib/api';
import { fullDay } from '../../lib/dates';
import type { HoldingDetail } from '../../lib/invest';
import { rupees } from '../../lib/money';
import { toCount } from './AddHolding';

/** On the day: one tap adds the units, or skips this month. fund: only where more than one SIP can ask. */
export function SipDone({ id, sip, fund }: { id: number; sip: Pick<NonNullable<HoldingDetail['sip']>, 'amountPaise' | 'nextDue' | 'unitsGuess'>; fund?: string }) {
  const { busy, error, setError, save } = useSave();
  const [units, setUnits] = useState(sip.unitsGuess ? String(sip.unitsGuess) : '');
  const done = (skip: boolean) => {
    const count = toCount(units);
    if (!skip && !count) return setError('Type the units from your statement.');
    return save(() => api(`/investments/${id}/sip/done`, 'POST', { due: sip.nextDue, units: skip ? undefined : count }), skip ? 'Skipped this month' : 'SIP added');
  };
  return (
    <section className="stack">
      <div>
        <h2 className="label">Did your SIP of <Amt>{rupees(sip.amountPaise)}</Amt> go through?</h2>
        {fund && <p className="soft">{fund}, {fullDay(sip.nextDue)}</p>}
      </div>
      <Box label={sip.unitsGuess ? 'Units you got. This is my guess, your statement is right' : 'Units you got, from your statement'} number value={units} onChange={(v) => { setUnits(v); setError(''); }} />
      <Problem text={error} />
      <button type="button" className="wide" disabled={busy} onClick={() => done(false)}>Yes, add it</button>
      <button type="button" className="chip" disabled={busy} onClick={() => done(true)}>No, skip this month</button>
    </section>
  );
}
