import { useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router';
import { Amt, BackHeader, Box, Chips, DateBox, Problem, Switch, useBack, useSave, Wait } from '../../components/ui';
import { api } from '../../lib/api';
import { useCards } from '../../lib/cards';
import { usable, useAccounts } from '../../lib/data';
import { fullDay, indiaToday } from '../../lib/dates';
import { whole, type Fd } from '../../lib/invest';
import { rupees, signed, toInput, toPaise } from '../../lib/money';

export function FdPage() {
  const id = Number(useParams().id);
  const fd = useQuery({ queryKey: ['investments', 'fd', id], queryFn: () => api<Fd>(`/investments/fd/${id}`) });
  if (!fd.data) return <div className="screen"><BackHeader title="Fixed deposit" /><Wait error={fd.error} retry={() => fd.refetch()} /></div>;
  return <Open key={id} fd={fd.data} />;
}

function Open({ fd }: { fd: Fd }) {
  const back = useBack();
  const gone = ['investments', 'fd', fd.id];
  const navigate = useNavigate();
  const accounts = usable(useAccounts().data).filter((a) => a.type !== 'INVESTMENT' && a.type !== 'CARD');
  const card = useCards().data?.find((c) => c.details?.fd?.id === fd.id);
  const { busy, error, setError, save } = useSave();
  const [open, setOpen] = useState<'close' | 'renew' | 'bank' | null>(fd.matured ? 'close' : null);
  const [amount, setAmount] = useState(fd.matured ? toInput(whole(fd.maturityPaise)) : '');
  const [bankAmount, setBankAmount] = useState(fd.bankMaturityPaise ? toInput(fd.bankMaturityPaise) : '');
  const [rate, setRate] = useState(String(fd.rate));
  const [months, setMonths] = useState(String(fd.months));
  const [date, setDate] = useState(indiaToday());
  const [account, setAccount] = useState(fd.accountId);
  const change = (body: Partial<Fd>) => save(() => api(`/investments/fd/${fd.id}`, 'PUT', { bankMaturityPaise: fd.bankMaturityPaise, interestPaidOut: fd.interestPaidOut, remind: fd.remind, ...body }), 'Saved');
  const close = () => {
    const paise = toPaise(amount);
    if (!paise || paise < 0) return setError('Type how much came back.');
    return save(() => api(`/investments/fd/${fd.id}/close`, 'POST', { receivedPaise: paise, date, accountId: account }), 'FD closed', { gone, after: () => back('/investments') });
  };
  const renew = () => {
    const paise = toPaise(amount);
    if (!paise || paise < 0) return setError('Type the new amount.');
    if (!rate || Number(rate) > 20 || !Number(months)) return setError('Type the new rate and months.');
    let id = 0;
    return save(async () => { id = (await api<{ id: number }>(`/investments/fd/${fd.id}/renew`, 'POST', { amountPaise: paise, rate, months: Number(months) })).id; }, 'FD renewed', { gone, after: () => navigate(`/investments/fd/${id}`, { replace: true }) });
  };
  const bank = () => {
    const paise = bankAmount.trim() ? toPaise(bankAmount) : null;
    if (paise !== null && paise <= 0) return setError('Type an amount above ₹0.');
    return change({ bankMaturityPaise: paise });
  };
  return (
    <div className="screen">
      <BackHeader title={fd.name} />
      <section className="card">
        <h2 className="card-label">{fd.matured ? 'Matured' : 'Worth today'}</h2>
        <Amt block className={`big ${rupees(whole(fd.valuePaise)).length > 9 ? 'long' : 'mid'}`}>{rupees(whole(fd.valuePaise))}</Amt>
        <div className="card-bar"><div style={{ width: `${fd.barPercent}%` }} /></div>
        <div className="card-line"><span>You put in <Amt>{rupees(fd.amountPaise)}</Amt></span><Amt>{signed(whole(fd.valuePaise - fd.amountPaise))}</Amt></div>
      </section>
      <div className="glass list">
        <div><span className="soft">Interest a year</span><span className="label">{fd.rate}%</span></div>
        <div><span className="soft">Started on</span><span className="label">{fullDay(fd.startDate)}</span></div>
        <div><span className="soft">Matures on</span><span className="label">{fullDay(fd.maturityDate)}</span></div>
        <div><span className="soft">You get back</span><Amt className="label">{rupees(whole(fd.maturityPaise))}</Amt></div>
        {card && <Link to={`/plan/cards/${card.id}`}><span className="soft">Used for your card</span><span className="label cut">{card.name}</span></Link>}
      </div>
      {fd.matured && <section><h2 className="label gap-under">Did the money come back, or was it renewed?</h2>
        <div className="chips even"><button type="button" className="chip" aria-pressed={open === 'close'} onClick={() => setOpen('close')}>It came back</button><button type="button" className="chip" aria-pressed={open === 'renew'} onClick={() => setOpen('renew')}>Renewed</button></div></section>}
      {open === 'close' && <form className="stack" onSubmit={(e) => { e.preventDefault(); void close(); }}>
        {card && <p className="error" role="alert">{card.owedPaise > 0 ? <>{card.name} needs this FD, and you still owe <Amt>{rupees(card.owedPaise)}</Amt> on it. Pay the card first, and ask your bank before you close this FD.</> : <>{card.name} needs this FD. Ask your bank what happens to the card before you close it.</>}</p>}
        <Box label="How much came to your account" money value={amount} onChange={(v) => { setAmount(v); setError(''); }} />
        <DateBox label="On" value={date} max={indiaToday()} onChange={setDate} />
        <Chips label="Account" small items={accounts} value={account} onChange={setAccount} />
        <p className="soft">What you put in comes back as a transfer. Only the interest counts as income.</p>
        <button type="submit" className="wide" disabled={busy}>Close this FD</button>
      </form>}
      {open === 'renew' && <form className="stack" onSubmit={(e) => { e.preventDefault(); void renew(); }}>
        <Box label="New amount" money value={amount} onChange={(v) => { setAmount(v); setError(''); }} />
        <div className="halves"><Box label="Interest a year, %" number value={rate} onChange={setRate} /><Box label="Months" number value={months} onChange={setMonths} /></div>
        <button type="submit" className="wide" disabled={busy}>Save the new FD</button>
      </form>}
      {open === 'bank' && <form className="stack" onSubmit={(e) => { e.preventDefault(); void bank(); }}>
        <Box label="Your bank's maturity amount" money value={bankAmount} onChange={(v) => { setBankAmount(v); setError(''); }} />
        <p className="soft">It is on your FD receipt. Leave it empty to use my sum.</p>
        <button type="submit" className="wide" disabled={busy}>Save amount</button>
      </form>}
      <Problem text={error} />
      <div className="stack">
        <Switch on={fd.remind} disabled={busy} onChange={(on) => change({ remind: on })} title="Remind me" detail="7 days before it matures" />
        <Switch on={fd.interestPaidOut} disabled={busy} onChange={(on) => change({ interestPaidOut: on })} title="Interest is paid to my account" detail="The value stays the same. Add the interest as income when it comes" />
      </div>
      {!fd.matured && <div className="row">
        <button type="button" className="link" onClick={() => setOpen(open === 'bank' ? null : 'bank')}>Use my bank's amount</button>
        <button type="button" className="link" onClick={() => { setAmount(''); setOpen(open === 'close' ? null : 'close'); }}>Closed early</button>
      </div>}
      <p className="soft">Tax that the bank takes from the interest (TDS) is not in this sum.</p>
      <button type="button" className="link danger" disabled={busy} onClick={() => save(() => api(`/investments/${fd.id}`, 'DELETE'), 'FD removed', { gone, after: () => back('/investments'), undo: () => api(`/investments/${fd.id}/restore`, 'POST') })}>Added by mistake? Remove it</button>
    </div>
  );
}
