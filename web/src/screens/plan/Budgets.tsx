import { useState } from 'react';
import { Link, useParams } from 'react-router';
import { Amt, BackHeader, Box, Problem, Switch, useBack, useSave, Wait } from '../../components/ui';
import { Icon } from '../../components/Icon';
import { api } from '../../lib/api';
import { rupees, toInput, toPaise } from '../../lib/money';
import { useBudgets, type Budget } from '../../lib/plan';

const PICTURES = [
  ['food', 'Food'], ['travel', 'Travel'], ['shopping', 'Shopping'], ['bills', 'Bills'], ['fun', 'Fun'], ['health', 'Health'], ['gym', 'Gym'],
  ['family', 'Family'], ['gift', 'Gift'], ['study', 'Study'], ['phone', 'Phone'], ['trip', 'Trip'], ['other', 'Other'],
] as const;

export function BudgetForm() {
  const id = Number(useParams().id);
  const budgets = useBudgets();
  const budget = budgets.data?.find((b) => b.categoryId === id);
  if (!budgets.data) return <div className="screen"><BackHeader title="Budget" /><Wait error={budgets.error} retry={() => budgets.refetch()} /></div>;
  if (!budget) return <div className="screen"><BackHeader title="Budget" /><div className="glass empty"><div className="label">This budget is gone</div><Link className="link row" to="/plan">Go to Plan</Link></div></div>;
  return <Edit key={id} budget={budget} />;
}

function Edit({ budget: b }: { budget: Budget }) {
  const back = useBack();
  const { busy, error, setError, save } = useSave();
  const [limit, setLimit] = useState(b.hasLimit ? toInput(b.limitPaise) : '');
  const head = !b.hasLimit ? b.spentPaise : Math.abs(b.leftPaise);
  const submit = () => {
    const paise = toPaise(limit);
    if (!paise || paise < 0) return setError('Type the most you want to spend in a month.');
    return save(() => api(`/budgets/${b.categoryId}`, 'PUT', { amountPaise: paise }), 'Budget saved', { after: () => back('/budgets') });
  };
  return (
    <form className="screen" onSubmit={(e) => { e.preventDefault(); void submit(); }}>
      <BackHeader title={b.category}><Icon name={b.icon} /></BackHeader>
      <section className="card">
        <h2 className="card-label">{!b.hasLimit ? 'Spent this month' : b.leftPaise < 0 ? 'Over this month' : 'Left this month'}</h2>
        <Amt block className={`big ${rupees(head).length > 8 ? 'long' : 'mid'}`}>{rupees(head)}</Amt>
        {b.hasLimit && <>
          <div className="card-bar"><div style={{ width: `${b.barPercent}%` }} /></div>
          <div className="card-line"><span><Amt>{rupees(b.spentPaise)}</Amt> spent</span><span>Limit <Amt>{rupees(b.limitPaise)}</Amt></span></div>
        </>}
      </section>
      <div className="stack">
        <Box label="Limit for a month" money value={limit} onChange={(v) => { setLimit(v); setError(''); }} />
        <p className="soft">A new limit starts this month. Earlier months keep the old one.</p>
      </div>
      <Problem text={error} />
      <button type="submit" className="wide" disabled={busy}>Save budget</button>
      <div className="row">
        <Link className="link row" to={`/history?category=${b.categoryId}`}>See its payments</Link>
        {b.hasLimit && <button type="button" className="link danger" disabled={busy}
          onClick={() => save(() => api(`/budgets/${b.categoryId}`, 'DELETE'), 'Limit removed', { after: () => back('/budgets'), undo: () => api(`/budgets/${b.categoryId}`, 'PUT', { amountPaise: b.limitPaise }) })}>Remove limit</button>}
      </div>
    </form>
  );
}

export function NewBudget() {
  const back = useBack();
  const { busy, error, setError, save } = useSave();
  const [name, setName] = useState('');
  const [icon, setIcon] = useState('');
  const [limit, setLimit] = useState('');
  const [counts, setCounts] = useState(true);
  const submit = () => {
    const paise = toPaise(limit);
    if (!name.trim()) return setError('Give it a name.');
    if (!icon) return setError('Choose a picture.');
    if (!paise || paise < 0) return setError('Type the most you want to spend in a month.');
    return save(() => api('/budgets', 'POST', { name, icon, amountPaise: paise, countsInDailyLimit: counts }), 'Budget added', { after: () => back('/budgets') });
  };
  return (
    <form className="screen" onSubmit={(e) => { e.preventDefault(); void submit(); }}>
      <BackHeader title="Add budget" />
      <Box label="Name" value={name} onChange={(v) => { setName(v); setError(''); }} maxLength={30} placeholder="Pets, gifts, courses" />
      <section>
        <h2 className="label">Picture</h2>
        <div role="group" aria-label="Picture" className="pictures">
          {PICTURES.map(([id, label]) => <button key={id} type="button" className="cat" aria-label={label} aria-pressed={icon === id} onClick={() => { setIcon(id); setError(''); }}><Icon name={id} /></button>)}
        </div>
      </section>
      <div className="stack">
        <Box label="Limit for a month" money value={limit} onChange={(v) => { setLimit(v); setError(''); }} />
        <Switch on={counts} onChange={setCounts} title="Counts in my daily limit" detail="Turn off for big planned costs" />
      </div>
      <Problem text={error} />
      <button type="submit" className="wide" disabled={busy}>Save budget</button>
    </form>
  );
}
