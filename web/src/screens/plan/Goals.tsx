import { useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router';
import { Icon } from '../../components/Icon';
import { Amt, BackHeader, Box, DateBox, Problem, Switch, useBack, useSave, Wait } from '../../components/ui';
import { api } from '../../lib/api';
import { addDays, dayName, indiaToday, shortDay } from '../../lib/dates';
import { rupees, signed, toInput, toPaise } from '../../lib/money';
import { useGoals, type Goal } from '../../lib/plan';

export function Goals() {
  const goals = useGoals();
  if (!goals.data) return <div className="screen"><BackHeader title="Goals" /><Wait error={goals.error} retry={() => goals.refetch()} /></div>;
  const saved = goals.data.reduce((s, g) => s + g.savedPaise, 0);
  const month = goals.data.reduce((s, g) => s + g.perMonthPaise, 0);
  return (
    <div className="screen">
      <BackHeader title="Goals"><Link to="/plan/goals/new" className="glass round" aria-label="Add a goal"><Icon name="line-plus" /></Link></BackHeader>
      {goals.data.length > 0 && (
        <section className="card">
          <h2 className="card-label">Saved for your goals</h2>
          <Amt block className={`big ${rupees(saved).length > 8 ? 'long' : 'mid'}`}>{rupees(saved)}</Amt>
          <div className="card-line card-part"><span>{month ? 'Save each month' : 'Every goal is reached'}</span>{month > 0 && <Amt>{rupees(month)}</Amt>}</div>
        </section>
      )}
      {goals.data.map((g) => (
        <Link key={g.id} to={`/plan/goals/${g.id}`} className="glass thing">
          <span className="row label"><span className="cut">{g.name}</span><Amt>{rupees(g.savedPaise)}</Amt></span>
          <span className="row soft"><span>{g.perMonthPaise ? <>Save <Amt>{rupees(g.perMonthPaise)}</Amt> a month to reach it</> : 'You reached it'}</span></span>
          <span className="thing-bar"><span style={{ width: `${g.barPercent}%`, background: '#6A44D6' }} /></span>
          <span className="row soft under"><span>of <Amt>{rupees(g.targetPaise)}</Amt></span><span>{shortDay(g.targetDate)}</span></span>
        </Link>
      ))}
      {!goals.data.length && <div className="glass empty"><div className="label">No goals yet</div><p className="soft">A bike, a trip, or an emergency fund. I will tell you how much to save each month.</p></div>}
      <Link to="/plan/goals/new" className="wide row centre">Add a goal</Link>
    </div>
  );
}

export function GoalForm() {
  const { id } = useParams();
  const [idea] = useSearchParams();
  const goals = useGoals();
  if (id === 'new' && idea.has('emergency')) return <div className="screen"><BackHeader title="Add an emergency fund" /><Fields emergencyPaise={Number(idea.get('emergency')) || 0} /></div>;
  if (id === 'new') return <div className="screen"><BackHeader title="Add a goal" /><Fields /></div>;
  if (!goals.data) return <div className="screen"><BackHeader title="Goal" /><Wait error={goals.error} retry={() => goals.refetch()} /></div>;
  const goal = goals.data.find((g) => g.id === Number(id));
  if (!goal) return <div className="screen"><BackHeader title="Goal" /><div className="glass empty"><div className="label">This goal is gone</div></div></div>;
  return <Open key={goal.id} goal={goal} />;
}

function Open({ goal: g }: { goal: Goal }) {
  const { busy, error, setError, save } = useSave();
  const [amount, setAmount] = useState('');
  const [edit, setEdit] = useState(false);
  const today = indiaToday();
  const put = (sign: 1 | -1) => {
    const paise = toPaise(amount);
    if (!paise || paise < 0) return setError('Type an amount above ₹0.');
    let entry = 0;
    return save(async () => { entry = (await api<{ id: number }>(`/goals/${g.id}/entries`, 'POST', { amountPaise: sign * paise })).id; },
      sign > 0 ? 'Added to your goal' : 'Taken out', { after: () => setAmount(''), undo: () => api(`/goals/${g.id}/entries/${entry}`, 'DELETE') });
  };
  return (
    <div className="screen">
      <BackHeader title={g.name} />
      <section className="card">
        <h2 className="card-label">Saved so far</h2>
        <Amt block className={`big ${rupees(g.savedPaise).length > 8 ? 'long' : 'mid'}`}>{rupees(g.savedPaise)}</Amt>
        <div className="card-bar"><div style={{ width: `${g.barPercent}%` }} /></div>
        <div className="card-line"><span>of <Amt>{rupees(g.targetPaise)}</Amt></span><span>by {shortDay(g.targetDate)}</span></div>
        <div className="card-part"><div className="card-small">Save each month</div><Amt block className="card-value">{g.perMonthPaise ? rupees(g.perMonthPaise) : 'Reached'}</Amt></div>
      </section>
      <div className="stack">
        <Box label="Amount" money value={amount} onChange={(v) => { setAmount(v); setError(''); }} />
        <Problem text={error} />
        <button type="button" className="wide" disabled={busy} onClick={() => put(1)}>Add to this goal</button>
        <button type="button" className="chip" disabled={busy} onClick={() => put(-1)}>Take out</button>
      </div>
      <p className="soft">This is a count. The money stays in your bank.</p>
      {g.entries.length > 0 && <div className="glass list">
        {g.entries.map((e) => <div key={e.id}><span className="soft">{dayName(e.date, today)}</span><Amt className={`list-amount${e.amountPaise > 0 ? ' in' : ''}`}>{signed(e.amountPaise)}</Amt></div>)}
      </div>}
      {edit ? <Fields goal={g} /> : <button type="button" className="link" onClick={() => setEdit(true)}>Change this goal</button>}
    </div>
  );
}

/** emergencyPaise: an emergency fund with this amount, already filled in for him to change. */
function Fields({ goal, emergencyPaise }: { goal?: Goal; emergencyPaise?: number }) {
  const back = useBack();
  const { busy, error, setError, save } = useSave();
  const [name, setName] = useState(goal?.name ?? (emergencyPaise === undefined ? '' : 'Emergency fund'));
  const [target, setTarget] = useState(goal ? toInput(goal.targetPaise) : emergencyPaise ? toInput(emergencyPaise) : '');
  const [by, setBy] = useState(goal?.targetDate ?? addDays(indiaToday(), emergencyPaise === undefined ? 365 : 730));
  const [emergency, setEmergency] = useState(goal?.emergency ?? emergencyPaise !== undefined);
  const submit = () => {
    const paise = toPaise(target);
    if (!name.trim()) return setError('Give it a name.');
    if (!paise || paise < 0) return setError('Type how much you need.');
    if (!by) return setError('Choose a date.');
    return save(() => api(goal ? `/goals/${goal.id}` : '/goals', goal ? 'PUT' : 'POST', { name, targetPaise: paise, targetDate: by, emergency }), 'Goal saved', { after: () => { if (!goal) back('/plan/goals'); } });
  };
  return (
    <form className="stack" onSubmit={(e) => { e.preventDefault(); void submit(); }}>
      <Box label="Name" value={name} onChange={(v) => { setName(v); setError(''); }} maxLength={40} placeholder="Bike, trip, laptop" />
      <Box label="How much do you need?" money value={target} onChange={(v) => { setTarget(v); setError(''); }} />
      <DateBox label="By when" value={by} onChange={setBy} />
      <Switch on={emergency} onChange={(on) => { setEmergency(on); if (on && !name) setName('Emergency fund'); }} title="Emergency fund" detail="Money for 3 to 6 months of bills. Stays on top" />
      <Problem text={error} />
      <button type="submit" className="wide" disabled={busy}>Save goal</button>
      {goal && <button type="button" className="link danger" disabled={busy} onClick={() => save(() => api(`/goals/${goal.id}`, 'DELETE'), 'Goal removed', { after: () => back('/plan/goals') })}>Remove this goal</button>}
    </form>
  );
}
