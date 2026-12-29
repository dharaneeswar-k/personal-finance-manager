import { useState } from 'react';
import { Icon } from '../../components/Icon';
import { RowList } from '../../components/RowList';
import { SumLine } from '../../components/SumLine';
import { Amt, BackHeader, Box, Chips, Problem, useBack, useSave, Wait } from '../../components/ui';
import { api } from '../../lib/api';
import { monthName } from '../../lib/dates';
import { rupees, toInput, toPaise } from '../../lib/money';
import { daily, emergencyTarget, ofSalary, useSplit, usePayDay, type LineKind, type SplitPart, type SplitPlan } from '../../lib/payday';
import { cardSize } from './PayDay';

type How = 'AUTO' | 'RUPEES' | 'PERCENT';
/** A part while he changes it. key: stays the same while he types. */
type Draft = { key: string; part: SplitPart | null; kind: LineKind; name: string; how: How; text: string };

const draft = (p: SplitPart): Draft => ({ key: p.kind + (p.ref ?? `own${p.rule!.id}`), part: p, kind: p.kind, name: p.name, how: !p.rule ? 'AUTO' : p.rule.percent !== null ? 'PERCENT' : 'RUPEES', text: p.rule ? (p.rule.percent !== null ? String(p.rule.percent) : toInput(p.rule.amount!)) : '' });

/** His own split: every goal and big cost, and parts that he adds. The bills are not here, they have to be paid. */
export function MySplit() {
  const split = useSplit();
  const pay = usePayDay();
  return (
    <div className="screen">
      <BackHeader title="My split" />
      {split.data && pay.data ? <Form key={split.dataUpdatedAt} plan={split.data} running={pay.data.state === 'RUNNING'} /> : <Wait error={split.error ?? pay.error} retry={() => { void split.refetch(); void pay.refetch(); }} />}
    </div>
  );
}

function Form({ plan, running }: { plan: SplitPlan; running: boolean }) {
  const back = useBack();
  const { busy, error, setError, save } = useSave();
  const [drafts, setDrafts] = useState(() => plan.parts.map(draft));
  const [count, setCount] = useState(0);
  const change = (key: string, to: Partial<Draft>) => { setError(''); setDrafts(drafts.map((d) => (d.key === key ? { ...d, ...to } : d))); };
  const typed = (d: Draft) => (d.how === 'PERCENT' ? (/^\d{1,3}$/.test(d.text) && Number(d.text) <= 100 ? ofSalary(plan.salaryPaise, Number(d.text)) : null) : toPaise(d.text));
  const amountOf = (d: Draft) => (d.how === 'AUTO' ? d.part!.autoPaise! : Math.min(typed(d) ?? 0, d.part?.neededPaise ?? Infinity));
  const day = daily(plan, drafts.reduce((s, d) => s + Math.max(0, amountOf(d)), 0));
  const tight = day.tooMuch > 0 || (plan.usualADayPaise !== null && day.aDay < plan.usualADayPaise);
  const unchanged = drafts.every((d, i) => plan.parts[i] && amountOf(d) === plan.parts[i].amountPaise) && drafts.length === plan.parts.length;
  const canFit = tight && unchanged && plan.parts.some((p) => p.fitPaise < p.amountPaise);
  const submit = () => {
    for (const d of drafts) {
      if (!d.name.trim()) return setError('Give each part a name.');
      if (d.how !== 'AUTO' && (typed(d) === null || typed(d)! < 0)) return setError(d.how === 'PERCENT' ? `Type a percent from 0 to 100 for ${d.name}.` : `Type an amount for ${d.name}.`);
    }
    const parts = drafts.filter((d) => d.how !== 'AUTO').map((d) => ({ id: d.part?.ref == null ? d.part?.rule?.id : undefined, kind: d.kind, ref: d.part?.ref ?? null, name: d.name.trim(), ...(d.how === 'PERCENT' ? { percent: Number(d.text) } : { amountPaise: typed(d)! }) }));
    return save(async () => {
      await api('/payday/split', 'PUT', { parts });
      if (running) await api('/payday/again', 'POST', {});
    }, running ? 'Saved, and your days are planned again' : 'Split saved', { after: () => back('/payday') });
  };
  return (
    <>
      <section className="card" aria-live="polite">
        <h2 className="card-label">{day.tooMuch ? 'Too much by' : running ? 'Each day, from your next salary' : 'You can spend each day'}</h2>
        <Amt block className={cardSize(rupees(day.tooMuch || day.aDay))}>{rupees(day.tooMuch || day.aDay)}</Amt>
        <div className="fd-line"><div><div className="card-small">From your salary</div><Amt block className="card-value">{rupees(plan.salaryPaise)}</Amt></div><div><div className="card-small">For {plan.days} days</div><Amt block className="card-value">{rupees(day.pool)}</Amt></div></div>
      </section>
      {tight && <div className="glass empty">
        <div className="label">{day.tooMuch ? 'Your parts are more than your salary' : <>You usually spend <Amt>{rupees(plan.usualADayPaise!)}</Amt> a day</>}</div>
        <p className="soft">{canFit ? 'I can make your parts smaller, each by the same share.' : 'Make a part smaller, so the days have enough.'}</p>
        {canFit && <button type="button" className="chip on mt" onClick={() => setDrafts(drafts.map((d, i) => ({ ...d, how: 'RUPEES', text: toInput(plan.parts[i]!.fitPaise) })))}>Make it fit</button>}
      </div>}
      <section>
        <h2 className="title">First, what you must pay</h2>
        <div className="glass list mt">
          {plan.gonePaise > 0 && <SumLine name="Already gone" text="Since the salary came" amount={rupees(plan.gonePaise)} />}
          <SumLine name="Bills, EMIs and cards" text={plan.must.length ? `${plan.must.length} to pay` : 'Nothing to pay'} amount={rupees(plan.mustPaise)} />
          {plan.sipsPaise > 0 && <SumLine name="Monthly SIPs" text={plan.sips.map((s) => s.name).join(', ')} amount={rupees(plan.sipsPaise)} />}
        </div>
      </section>
      <section className="stack">
        <h2 className="title">Then, your parts</h2>
        {drafts.map((d) => <PartBox key={d.key} d={d} amount={amountOf(d)} change={(to) => change(d.key, to)} remove={() => setDrafts(drafts.filter((x) => x.key !== d.key))} />)}
        <button type="button" className="add-tile" onClick={() => { setDrafts([...drafts, { key: `new${count}`, part: null, kind: 'SAVE', name: '', how: 'RUPEES', text: '' }]); setCount(count + 1); }}><Icon name="line-add" />Add a part</button>
        <p className="soft">What is left after this is for daily spending.</p>
      </section>
      {!plan.parts.some((p) => p.icon === 'fixed-deposit') && <section>
        <h2 className="title">An idea</h2>
        <RowList rows={[{ to: `/plan/goals/new?emergency=${emergencyTarget(plan)}`, icon: 'fixed-deposit', name: 'Add an emergency fund', text: '3 months without a salary', paise: emergencyTarget(plan) }]} />
      </section>}
      <div className="last stack">
        <Problem text={error} />
        <button type="button" className="wide" disabled={busy || day.tooMuch > 0} onClick={submit}>{running ? 'Save and plan again' : 'Save my split'}</button>
      </div>
    </>
  );
}

function PartBox({ d, amount, change, remove }: { d: Draft; amount: number; change: (to: Partial<Draft>) => void; remove: () => void }) {
  const p = d.part, own = p?.ref == null;
  // With this much each month, the goal is reached in this month.
  const months = p?.neededPaise && amount > 0 ? Math.ceil(p.neededPaise / amount) : null;
  return (
    <div className="glass thing">
      {own ? <div className="stack gap-under">
        <Box label="Name" value={d.name} onChange={(name) => change({ name })} maxLength={40} placeholder="Home, gold, new phone" />
        <Chips label="For" small items={[{ id: 'SAVE' as LineKind, name: 'To save' }, { id: 'INVEST' as LineKind, name: 'To invest' }]} value={d.kind} onChange={(kind) => change({ kind })} />
      </div> : <div className="row label"><span className="cut">{d.name}</span><Amt>{rupees(amount)}</Amt></div>}
      {!own && <div className="soft">{months ? (p!.kind === 'COST' ? `Ready in ${months} ${months === 1 ? 'month' : 'months'}, needed in ${monthName(p!.by!)}` : `Reached in ${months} ${months === 1 ? 'month' : 'months'}`) : 'Nothing goes to it'}</div>}
      <div className="stack mt">
        <Chips label={`How much for ${d.name || 'this part'}`} small items={[...(own ? [] : [{ id: 'AUTO' as How, name: 'What it needs' }]), { id: 'RUPEES' as How, name: '₹' }, { id: 'PERCENT' as How, name: '% of salary' }]} value={d.how}
          onChange={(how) => change({ how, text: how === 'RUPEES' ? toInput(amount) : how === 'PERCENT' ? '10' : '' })} />
        {d.how !== 'AUTO' && <Box label={d.how === 'PERCENT' ? 'Percent' : 'Each pay day'} money={d.how === 'RUPEES'} number={d.how === 'PERCENT'} unit={d.how === 'PERCENT' ? '%' : undefined} value={d.text} onChange={(text) => change({ text })} />}
        {d.how === 'PERCENT' && <p className="soft">This is <Amt>{rupees(amount)}</Amt>.</p>}
        {own && <button type="button" className="link danger" onClick={remove}>Remove this part</button>}
      </div>
    </div>
  );
}
