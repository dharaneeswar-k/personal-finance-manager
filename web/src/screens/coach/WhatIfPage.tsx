import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { Amt, BackHeader, Box, Chips, Problem, Wait } from '../../components/ui';
import { WorthLine } from '../../components/WorthLine';
import { api } from '../../lib/api';
import { chance, useCoach, type PriceRise, type WhatIf, type YearWith } from '../../lib/coach';
import { fullDay } from '../../lib/dates';
import { whole } from '../../lib/invest';
import { commas, rupees, toPaise } from '../../lib/money';

type Kind = 'salary' | 'spend' | 'prices' | 'emi' | 'buy';
type Ask = { salary: number; spend: number; prices: number; emi: string; months: string; buy: string };
const NONE: Ask = { salary: 100, spend: 100, prices: 0, emi: '', months: '12', buy: '' };
const KINDS: { id: Kind; name: string }[] = [{ id: 'salary', name: 'Salary' }, { id: 'spend', name: 'Spending' }, { id: 'prices', name: 'Prices' }, { id: 'emi', name: 'New EMI' }, { id: 'buy', name: 'Big buy' }];
const SALARY = [{ id: 0, name: 'It stops' }, { id: 80, name: '20% less' }, { id: 110, name: '10% more' }, { id: 120, name: '20% more' }];
const SPEND = [{ id: 80, name: '20% less' }, { id: 90, name: '10% less' }, { id: 110, name: '10% more' }, { id: 120, name: '20% more' }];

const whole100 = (text: string | null) => { const n = Number(text); return text && Number.isSafeInteger(n) && n > 0 ? commas(String(Math.round(n / 100))) : ''; };
const number = (text: string | null, other: number) => (text !== null && /^\d{1,3}$/.test(text) ? Number(text) : other);

/** One year from now, twice: as it goes now, and with what he changes. Several changes count together. */
export function WhatIfPage() {
  const [params] = useSearchParams();
  const [ask, setAsk] = useState<Ask>(() => ({ salary: number(params.get('salary'), 100), spend: number(params.get('spend'), 100), prices: number(params.get('prices'), 0), emi: whole100(params.get('emi')), months: '12', buy: whole100(params.get('buy')) }));
  const [kind, setKind] = useState<Kind>(KINDS.find((k) => params.has(k.id))?.id ?? 'salary');
  const rises = useCoach<PriceRise[]>('prices');
  const emi = toPaise(ask.emi || '0') ?? 0, buy = toPaise(ask.buy || '0') ?? 0, months = Number(ask.months) || 0;
  const query = new URLSearchParams();
  if (ask.salary !== 100) query.set('salary', String(ask.salary));
  if (ask.spend !== 100) query.set('spend', String(ask.spend));
  if (ask.prices) query.set('prices', String(ask.prices));
  if (emi > 0 && months > 0) { query.set('emiPaise', String(emi)); query.set('months', String(months)); }
  if (buy > 0) query.set('buyPaise', String(buy));
  const path = `/coach/what-if?${query}`;
  const year = useQuery({ queryKey: ['coach', path], queryFn: () => api<WhatIf>(path), placeholderData: keepPreviousData });
  const set = (part: Partial<Ask>) => setAsk({ ...ask, ...part });
  const flip = (key: 'salary' | 'spend' | 'prices', none: number) => (v: number) => set({ [key]: ask[key] === v ? none : v });
  const changes = [
    ask.salary === 0 ? 'no salary' : ask.salary !== 100 ? `${Math.abs(ask.salary - 100)}% ${ask.salary > 100 ? 'more' : 'less'} salary` : '',
    ask.spend !== 100 ? `${Math.abs(ask.spend - 100)}% ${ask.spend > 100 ? 'more' : 'less'} spending` : '', ask.prices ? `prices up ${ask.prices}%` : '', emi > 0 && months > 0 ? 'a new EMI' : '', buy > 0 ? 'one big buy' : '',
  ].filter(Boolean);
  const last = rises.data?.[0], real = last && Math.round(last.percent);
  if (year.data && !year.data.now) return (
    <div className="screen"><BackHeader title="What if?" /><div className="glass empty"><div className="label">I need one thing first</div><p className="soft">Set your daily limit. Then I can look one year ahead. After 4 weeks of entries I use your real spending.</p><Link to="/undiyal" className="wide mt">Set a daily limit</Link></div></div>
  );
  return (
    <div className="screen">
      <BackHeader title="What if?" />
      <section className="stack">
        <Chips label="What changes" small items={KINDS} value={kind} onChange={setKind} />
        {kind === 'salary' && <Chips label="Your salary" small items={SALARY} value={ask.salary} onChange={flip('salary', 100)} />}
        {kind === 'spend' && <Chips label="Your spending" small items={SPEND} value={ask.spend} onChange={flip('spend', 100)} />}
        {kind === 'prices' && <>
          <Chips label="Prices in one year" small items={[...new Set([...(real ? [real] : []), 5, 8, 10])].sort((a, b) => a - b).map((n) => ({ id: n, name: `${n}% higher` }))} value={ask.prices} onChange={flip('prices', 0)} />
          {last && <p className="soft">In {last.year} prices in India rose {last.percent.toFixed(1)}% (World Bank).</p>}
        </>}
        {kind === 'emi' && <div className="halves"><Box label="EMI a month" money value={ask.emi} placeholder="0" onChange={(v) => set({ emi: commas(v) })} /><Box label="For" number unit="months" value={ask.months} onChange={(v) => set({ months: v.replace(/\D/g, '').slice(0, 3) })} /></div>}
        {kind === 'buy' && <Box label="It costs, paid today" money value={ask.buy} placeholder="0" onChange={(v) => set({ buy: commas(v) })} />}
        {changes.length > 0 && <div className="row"><span className="soft">With {changes.join(', ')}</span><button type="button" className="link" onClick={() => setAsk(NONE)}>Clear</button></div>}
      </section>
      {year.data ? <Result y={year.data} now={year.data.now!} then={year.data.then!} changed={changes.length > 0} /> : <Wait error={year.error} retry={() => year.refetch()} />}
      {year.data && year.error && <Problem text={year.error.message} />}
    </div>
  );
}

function Result({ y, now, then, changed }: { y: WhatIf; now: YearWith; then: YearWith; changed: boolean }) {
  const big = rupees(whole(then.endPaise)), diff = whole(then.endPaise - now.endPaise);
  return (
    <>
      <section className="card" aria-live="polite">
        <h2 className="card-label">{then.emptyOn ? 'Your money is gone on' : 'In your accounts in one year'}</h2>
        {then.emptyOn ? <div className="big long">{fullDay(then.emptyOn)}</div> : <Amt block className={`big ${big.length > 8 ? 'long' : 'mid'}`}>{big}</Amt>}
        <div className="card-part card-lines">
          {changed && <div className="row"><span>If nothing changes</span><Amt>{rupees(whole(now.endPaise))}</Amt></div>}
          {changed && diff !== 0 && <div className="row"><span>{diff > 0 ? 'More' : 'Less'} after one year</span><Amt>{rupees(Math.abs(diff))}</Amt></div>}
          {then.safe !== null && <div className="row"><span>It lasts all year</span><b>{chance(then.safe)}</b></div>}
          {!changed && then.safe === null && <div className="row"><span>Choose what changes, above</span></div>}
        </div>
      </section>
      <section className="glass thing">
        <WorthLine key={then.steps.length} ahead label="Your money in the next 12 months" day={(d, i) => (i === 0 ? 'Today' : fullDay(d))} line={then.steps} under={changed ? now.steps.map((s) => s.amountPaise) : []}>
          {(i: number) => (changed ? <p className="soft">If nothing changes: <Amt>{rupees(whole(now.steps[i]!.amountPaise))}</Amt></p> : null)}
        </WorthLine>
        {changed && <div className="bar-key"><span className="k-out" style={{ marginLeft: 0 }} />With the change<span className="k-in k-next" />As now</div>}
      </section>
      <section>
        <h2 className="title">What I count</h2>
        <div className="glass list mt">
          <div><span className="soft">Comes in a month</span><Amt className="list-amount">{rupees(whole(y.incomePaise))}</Amt></div>
          <div><span className="soft">Bills and EMIs in a month</span><Amt className="list-amount">{rupees(whole(y.billsPaise))}</Amt></div>
          <div><span className="soft">{y.weeks ? `Spending a day, last ${y.weeks} weeks` : 'Spending a day, your limit'}</span><Amt className="list-amount">{rupees(whole(y.perDayPaise))}</Amt></div>
        </div>
        <p className="note">Only the money in your accounts. SIPs, big planned costs and the day each bill comes are counted too. This is a sum, not a promise.</p>
      </section>
    </>
  );
}
