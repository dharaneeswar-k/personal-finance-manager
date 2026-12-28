import { Link } from 'react-router';
import { BudgetTiles } from '../../components/BudgetTiles';
import { Icon } from '../../components/Icon';
import { Amt, BottomBar, Wait } from '../../components/ui';
import { useCards } from '../../lib/cards';
import { rupees } from '../../lib/money';
import { CardLine } from './Cards';
import { inDays, useBills, useBudgets, useGoals, usePeople, useYear } from '../../lib/plan';

export function Plan() {
  const budgets = useBudgets();
  const bills = useBills();
  const cards = useCards();
  const goals = useGoals();
  const people = usePeople();
  const year = useYear();
  const all = [budgets, bills, cards, goals, people, year];
  if (!budgets.data || !bills.data || !cards.data || !goals.data || !people.data || !year.data) {
    return <div className="screen"><h1 className="title">Plan</h1><Wait error={all.find((q) => q.error)?.error} retry={() => all.forEach((q) => q.refetch())} /><BottomBar current="Plan" /></div>;
  }
  const limited = budgets.data.filter((b) => b.hasLimit);
  const limit = limited.reduce((s, b) => s + b.limitPaise, 0);
  const spent = limited.reduce((s, b) => s + b.spentPaise, 0);
  const left = limit - spent;
  const bill = bills.data[0];
  // The card whose bill comes first, else the first card.
  const card = cards.data.filter((c) => c.details?.bill.openPaise).sort((a, b) => a.details!.bill.inDays - b.details!.bill.inDays)[0] ?? cards.data[0];
  const saved = goals.data.reduce((s, g) => s + g.savedPaise, 0);
  const perMonth = goals.data.reduce((s, g) => s + g.perMonthPaise, 0);
  const { owedToMePaise: owed, iOwePaise: owe } = people.data;
  const rows = [
    { to: '/plan/bills', icon: 'bills', name: 'Bills', text: bill ? <>{bill.name}, {inDays(bill.inDays)}</> : 'Rent, recharge, salary', amount: bill?.amountPaise },
    { to: '/plan/cards', icon: 'credit-card', name: 'Credit cards', text: card ? <CardLine card={card} /> : 'What you owe and when to pay', amount: cards.data.length ? cards.data.reduce((s, c) => s + Math.max(0, c.owedPaise), 0) : undefined },
    { to: '/plan/goals', icon: 'undiyal', name: 'Goals', text: goals.data.length ? perMonth ? <>Save <Amt>{rupees(perMonth)}</Amt> a month</> : 'All reached' : 'Save for something big', amount: goals.data.length ? saved : undefined },
    { to: '/plan/people', icon: 'family', name: 'Lent and borrowed', text: owed || owe ? owed ? 'They owe you' : 'You owe them' : 'All settled', amount: owed || owe || undefined },
    { to: '/plan/year', icon: 'trip', name: 'Big costs this year', text: year.data.perMonthPaise ? <>Save <Amt>{rupees(year.data.perMonthPaise)}</Amt> a month</> : 'Festivals, insurance, trips', amount: year.data.totalPaise || undefined },
    { to: '/plan/afford', icon: 'shopping', name: 'Can I afford this?', text: 'What is really free to spend', amount: undefined },
    { to: '/investments', icon: 'stocks', name: 'Investments', text: 'FD, stocks, funds and gold', amount: undefined },
  ];
  return (
    <div className="screen">
      <h1 className="title">Plan</h1>
      {limited.length > 0 && (
        <section className="card">
          <h2 className="card-label">{left < 0 ? 'Over your budgets this month' : 'Left in your budgets'}</h2>
          <Amt block className={`big ${rupees(Math.abs(left)).length > 8 ? 'long' : 'mid'}`}>{rupees(Math.abs(left))}</Amt>
          <div className="card-bar"><div style={{ width: `${Math.min(100, Math.round((spent / limit) * 100))}%` }} /></div>
          <div className="card-line"><span><Amt>{rupees(spent)}</Amt> spent</span><span>Limit <Amt>{rupees(limit)}</Amt></span></div>
        </section>
      )}
      <section>
        <h2 className="title">Budgets</h2>
        {!limited.length && <p className="soft" style={{ marginTop: 4 }}>Tap one to set how much you want to spend in a month.</p>}
        <BudgetTiles budgets={budgets.data} />
      </section>
      <section>
        <h2 className="title">Coming up and saving</h2>
        <div className="glass list mt">
          {rows.map((r) => (
            <Link key={r.to} to={r.to} className="pic-row">
              <Icon name={r.icon} />
              <span className="grow"><span className="block label">{r.name}</span><span className="block soft cut">{r.text}</span></span>
              {r.amount !== undefined && <Amt className="list-amount">{rupees(r.amount)}</Amt>}
              <Icon name="line-chevron" />
            </Link>
          ))}
        </div>
      </section>
      <BottomBar current="Plan" />
    </div>
  );
}
