import { useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { Link } from 'react-router';
import { Icon } from '../components/Icon';
import { Amt, BackHeader, Box, Chips, message, useToast, Wait } from '../components/ui';
import { api, refreshAll, type PotData } from '../lib/api';
import { usable, useAccounts } from '../lib/data';
import { dayName } from '../lib/dates';
import { rupees, signed, toPaise } from '../lib/money';
import { POT } from '../lib/pot';

export function Undiyal() {
  const pot = useQuery({ queryKey: ['undiyal'], queryFn: () => api<PotData>('/undiyal') });
  const [moving, setMoving] = useState(false);
  if (!pot.data) return <div className="screen"><BackHeader title={POT} /><Wait error={pot.error} retry={() => pot.refetch()} /></div>;
  const { started, totalPaise, yesterdayPaise, today, days } = pot.data;
  const soFar = today.limitPaise - today.spentPaise;
  const total = rupees(totalPaise);
  return (
    <div className="screen">
      <BackHeader title={POT} />
      <section className="card">
        <div className="row">
          <div className="grow"><h2 className="card-label">In the pot</h2><Amt block className={`big ${total.length > 7 ? 'long' : 'mid'}`}>{total}</Amt></div>
          <Icon name="undiyal" />
        </div>
        <div className="card-line card-part" style={{ display: 'block' }}>
          {!started ? 'Set a daily limit to start it.' : yesterdayPaise === null ? 'The first amount goes in at midnight.'
            : yesterdayPaise < 0 ? <><Amt>{rupees(-yesterdayPaise)}</Amt> taken out yesterday</> : <><Amt>{rupees(yesterdayPaise)}</Amt> added yesterday</>}
        </div>
      </section>
      <p className="soft">This is a count. The money is still in your bank.</p>
      {!started ? <Link to="/settings/limit" className="wide row centre">Set your daily limit</Link> : <>
        {totalPaise > 0 && (moving ? <Move max={totalPaise} done={() => setMoving(false)} /> : <button type="button" className="wide" onClick={() => setMoving(true)}>I moved this to savings</button>)}
        <section>
          <h2 className="title">Day by day</h2>
          <div className="glass list mt">
            <div><div><div className="label">Today</div><div className="soft">{soFar >= 0 ? <><Amt>{rupees(soFar)}</Amt> so far, goes in at midnight</> : <><Amt>{rupees(-soFar)}</Amt> over so far</>}</div></div></div>
            {days.map((d) => (
              <div key={d.date}>
                <div>
                  <div className="label">{dayName(d.date, today.date)}</div>
                  <div className="soft">Spent <Amt>{rupees(d.spentPaise)}</Amt> of <Amt>{rupees(d.limitPaise)}</Amt></div>
                  {d.overPaise > 0 && <div className="soft"><Amt>{rupees(d.overPaise)}</Amt> over, not carried on</div>}
                  {d.movedOutPaise > 0 && <div className="soft"><Amt>{rupees(d.movedOutPaise)}</Amt> moved to savings</div>}
                </div>
                <Amt block className={`list-amount${d.changePaise > 0 ? ' in' : ''}`}>{signed(d.changePaise)}</Amt>
              </div>
            ))}
          </div>
        </section>
      </>}
    </div>
  );
}

function Move({ max, done }: { max: number; done: () => void }) {
  const toast = useToast();
  const accounts = useAccounts();
  const [amount, setAmount] = useState('');
  const [account, setAccount] = useState<number | null>(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const save = async () => {
    const paise = toPaise(amount);
    if (!paise || paise < 0) return setError('Type how much you moved.');
    setBusy(true);
    try {
      const { id } = await api<{ id: number }>('/undiyal/moves', 'POST', { amountPaise: paise, accountId: account });
      await refreshAll();
      toast({ text: `${rupees(paise)} taken out of the ${POT}`, undo: () => api(`/undiyal/moves/${id}`, 'DELETE').then(() => refreshAll()) });
      done();
    } catch (e) {
      setError(message(e));
      setBusy(false);
    }
  };
  return (
    <section className="stack">
      <Box money label={`How much did you move? Up to ${rupees(max)}`} value={amount} onChange={(v) => { setAmount(v); setError(''); }} />
      <div className="soft">Which account is it in now?</div>
      <Chips label="Savings account" small items={usable(accounts.data).filter((a) => a.type === 'BANK')} value={account} onChange={setAccount} />
      {error && <p className="error" role="alert">{error}</p>}
      <button type="button" className="wide" disabled={busy} onClick={save}>Save</button>
      <button type="button" className="link" onClick={done}>Not now</button>
    </section>
  );
}
