import { useQuery } from '@tanstack/react-query';
import { useEffect, useRef, useState } from 'react';
import { useParams } from 'react-router';
import { Icon } from '../../components/Icon';
import { Amt, BackHeader, Box, Chips, DateBox, DayBox, Problem, useBack, useSave, Wait } from '../../components/ui';
import { api } from '../../lib/api';
import { usable, useAccounts } from '../../lib/data';
import { dayName, fullDay, indiaToday, longDay, nextOnDay, nth } from '../../lib/dates';
import { whole, type HoldingDetail } from '../../lib/invest';
import { rupees, signed, toInput, toPaise } from '../../lib/money';
import { inDays } from '../../lib/plan';
import { toCount } from './AddHolding';
import { FundPast } from './FundPast';
import { GoldPrice } from './GoldPrice';
import { SipDone } from './SipDone';

const UNIT = { STOCK: ['share', 'shares'], FUND: ['unit', 'units'], GOLD: ['gram', 'grams'], FD: ['', ''] } as const;
type Action = 'price' | 'buy' | 'sell' | 'quantity' | 'sip';
const price = (n: number) => `₹${n.toLocaleString('en-IN', { minimumFractionDigits: Number.isInteger(n) ? 0 : 2, maximumFractionDigits: 4 })}`;

export function HoldingPage() {
  const id = Number(useParams().id);
  const detail = useQuery({ queryKey: ['investments', id], queryFn: () => api<HoldingDetail>(`/investments/${id}`) });
  if (!detail.data) return <div className="screen"><BackHeader title="Investment" /><Wait error={detail.error} retry={() => detail.refetch()} /></div>;
  return <Open key={id} id={id} d={detail.data} />;
}

function Open({ id, d }: { id: number; d: HoldingDetail }) {
  const back = useBack();
  const { busy, error, setError, save } = useSave();
  const [action, setAction] = useState<Action | null>(d.gold && !d.gold.follows ? 'price' : null); // his gold needs today's price once
  const { holding: h, sip } = d;
  const many = UNIT[h.type][1];
  const profit = whole(h.valuePaise - h.putInPaise);
  const today = indiaToday();
  const actions: { id: Action; name: string }[] = [
    { id: 'price', name: 'Type a price' }, { id: 'buy', name: 'Buy more' }, ...(d.quantity ? [{ id: 'sell' as const, name: 'Sell' }] : []),
    ...(h.type === 'FUND' ? [{ id: 'sip' as const, name: sip ? 'Change SIP' : 'Monthly SIP' }] : []), ...(h.type === 'STOCK' ? [{ id: 'quantity' as const, name: 'Bonus or split' }] : []),
  ];
  return (
    <div className="screen">
      <BackHeader title={h.name} />
      <section className="card">
        <h2 className="card-label">Worth today</h2>
        <Amt block className={`big ${rupees(whole(h.valuePaise)).length > 9 ? 'long' : 'mid'}`}>{rupees(whole(h.valuePaise))}</Amt>
        <div className="card-line card-part"><span>You put in <Amt>{rupees(h.putInPaise)}</Amt></span><span>{profit < 0 ? 'Loss' : 'Profit'} <Amt>{signed(profit)}</Amt></span></div>
      </section>
      <div className="glass list">
        <div><span className="soft">You have</span><span className="label">{d.quantity.toLocaleString('en-IN', { maximumFractionDigits: 4 })} {d.quantity === 1 ? UNIT[h.type][0] : many}</span></div>
        {d.quantity > 0 && <div><span className="soft">Bought at</span><Amt className="label">{price(d.averagePrice)}</Amt></div>}
        {d.price !== null && <div><span className="soft">{d.priceTyped ? 'Your price' : 'Price'}, {dayName(d.priceDate!, today)}</span><Amt className="label">{price(d.price)}</Amt></div>}
        {sip && <button type="button" onClick={() => setAction('sip')}><span className="soft">SIP on the {nth(sip.day)}, {inDays(sip.inDays)}</span><span className="row"><Amt className="label">{rupees(sip.amountPaise)}</Amt><Icon name="line-chevron" /></span></button>}
      </div>
      {d.priceOld && <p className="soft">There is no new price since {longDay(d.priceDate!)}. You can type one.</p>}
      {d.gold && <GoldPrice gold={d.gold} gramPaise={Math.round((d.price ?? 0) * 100)} />}
      {h.type === 'FUND' && <FundPast id={id} />}
      {sip && sip.inDays <= 0 && <SipDone key={sip.nextDue} id={id} sip={sip} />}
      <Chips<Action | ''> label="What do you want to do?" small items={actions} value={action ?? ''} onChange={(a) => { setAction(a === action ? null : a as Action); setError(''); }} />
      {action && <ActionForm key={action} action={action} id={id} d={d} busy={busy} save={save} setError={setError} done={() => setAction(null)} />}
      <Problem text={error} />
      {d.lots.length + d.sales.length > 0 && <section>
        <h2 className="title">Buys and sales</h2>
        <div className="glass list mt">
          {d.sales.map((s) => <div key={`s${s.date}${s.quantity}${s.receivedPaise}`}><div><div className="label">Sold {s.quantity} {many}</div><div className="soft">{fullDay(s.date)}, <Amt className={s.profitPaise < 0 ? 'loss' : 'in'}>{signed(s.profitPaise)}</Amt></div></div><Amt className="list-amount">{rupees(s.receivedPaise)}</Amt></div>)}
          {d.lots.map((l, i) => <div key={`b${l.date}${i}`}><div><div className="label">Bought {l.quantity} {many}</div><div className="soft">{fullDay(l.date)}</div></div><Amt className="list-amount">{rupees(l.costPaise)}</Amt></div>)}
        </div>
      </section>}
      <button type="button" className="link danger" disabled={busy} onClick={() => save(() => api(`/investments/${id}`, 'DELETE'), 'Removed', { gone: ['investments', id], after: () => back('/investments'), undo: () => api(`/investments/${id}/restore`, 'POST') })}>Added by mistake? Remove it</button>
    </div>
  );
}

type FormProps = { action: Action; id: number; d: HoldingDetail; busy: boolean; save: ReturnType<typeof useSave>['save']; setError: (e: string) => void; done: () => void };
function ActionForm({ action, id, d, busy, save, setError, done }: FormProps) {
  const accounts = usable(useAccounts().data).filter((a) => a.type !== 'INVESTMENT');
  const [count, setCount] = useState('');
  const [money, setMoney] = useState(action === 'sip' && d.sip ? toInput(d.sip.amountPaise) : '');
  const today = indiaToday();
  const [date, setDate] = useState(today);
  const [day, setDay] = useState(d.sip?.day ?? 5);
  // The month stays: a SIP that is done for January goes on in February, also on its new day.
  const nextSip = nextOnDay(day, d.sip?.nextDue ?? today, today);
  const top = useRef<HTMLFormElement>(null);
  useEffect(() => { top.current?.scrollIntoView({ block: 'center' }); }, []);
  const [chosen, setAccount] = useState<number | null>(d.sip?.accountId ?? null);
  const account = chosen ?? accounts[0]?.id;
  const back = useBack();
  const many = UNIT[d.holding.type][1];
  const submit = () => {
    const quantity = toCount(count), paise = toPaise(money);
    if (['buy', 'sell', 'quantity'].includes(action) && !quantity) return setError(`Type how many ${many}.`);
    if (action === 'price') {
      const p = toCount(money);
      return p ? save(() => api(`/investments/${id}/price`, 'PUT', { price: p }), 'Price saved', { after: done }) : setError('Type a price above ₹0.');
    }
    if (action === 'quantity') return save(() => api(`/investments/${id}/quantity`, 'PUT', { quantity }), 'Saved', { after: done });
    if (!paise || paise < 0) return setError('Type an amount above ₹0.');
    if (action === 'buy') return save(() => api(`/investments/${id}/buy`, 'POST', { quantity, costPaise: paise, date, accountId: account }), 'Saved', { after: done });
    const all = Number(quantity) === d.quantity;
    if (action === 'sell') return save(() => api(`/investments/${id}/sell`, 'POST', { quantity, receivedPaise: paise, date, accountId: account }), 'Sale saved', all ? { gone: ['investments', id], after: () => back('/investments') } : { after: done });
    return save(() => api(`/investments/${id}/sip`, 'PUT', { amountPaise: paise, day, accountId: account, nextDue: nextSip }), 'SIP saved', { after: done });
  };
  const change = (set: (v: string) => void) => (v: string) => { set(v); setError(''); };
  return (
    <form ref={top} className="stack" onSubmit={(e) => { e.preventDefault(); void submit(); }}>
      {action !== 'price' && action !== 'sip' && <Box label={action === 'quantity' ? `How many ${many} do you have now?` : `How many ${many}?`} number value={count} onChange={change(setCount)} />}
      {action !== 'quantity' && <Box label={{ price: `Price for one ${UNIT[d.holding.type][0]} today`, buy: 'You paid in all, with charges', sell: 'You received, after charges', sip: 'Each month', quantity: '' }[action]} money value={money} onChange={change(setMoney)} />}
      {(action === 'buy' || action === 'sell') && <DateBox label="Date" value={date} max={today} onChange={setDate} />}
      {action === 'sip' && <><DayBox label="Day of the month" value={day} onChange={setDay} /><p className="soft">The next one is on {fullDay(nextSip)}.</p></>}
      {action !== 'price' && action !== 'quantity' && <Chips label="Account" small items={accounts} value={account ?? null} onChange={setAccount} />}
      {action === 'quantity' && <p className="soft">What you paid in all stays the same.</p>}
      <button type="submit" className="wide" disabled={busy}>{action === 'sip' ? 'Save SIP' : 'Save'}</button>
      {action === 'sip' && d.sip && <button type="button" className="link danger" disabled={busy} onClick={() => save(() => api(`/investments/${id}/sip`, 'DELETE'), 'SIP stopped', d.quantity ? { after: done } : { gone: ['investments', id], after: () => back('/investments') })}>Stop this SIP</button>}
    </form>
  );
}
