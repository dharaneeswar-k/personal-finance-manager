import { Link } from 'react-router';
import { DueList } from '../components/DueList';
import { RowList } from '../components/RowList';
import { Amt, BottomBar, Wait } from '../components/ui';
import { useCards } from '../lib/cards';
import { useDues } from '../lib/dues';
import { useSips, whole } from '../lib/invest';
import { rupees } from '../lib/money';
import { useLoans } from '../lib/loans';
import { inDays, useBills, useBudgets, useGoals, usePeople, useYear } from '../lib/plan';
import { EmiLine } from './loans/Loans';
import { CardLine } from './plan/Cards';

/** Everything that is coming: what he has to pay, what he saves for, and what he may spend. */
export function Plan() {
  const dues = useDues();
  const bills = useBills();
  const cards = useCards();
  const people = usePeople();
  const year = useYear();
  const sips = useSips();
  const loans = useLoans();
  const goals = useGoals();
  const budgets = useBudgets();
  if (!dues.data || !bills.data || !cards.data || !people.data || !year.data || !sips.data || !loans.data || !goals.data || !budgets.data) {
    const all = [dues, bills, cards, people, year, sips, loans, goals, budgets];
    return <div className="screen"><h1 className="title">Plan</h1><Wait error={all.find((q) => q.error)?.error} retry={() => all.forEach((q) => q.refetch())} /><BottomBar current="/plan" /></div>;
  }
  const { items, totalPaise: total, havePaise: have, shortPaise: short } = dues.data;
  const bill = bills.data[0];
  // The card whose bill comes first, else the first card.
  const card = cards.data.filter((c) => c.details?.bill.openPaise).sort((a, b) => a.details!.bill.inDays - b.details!.bill.inDays)[0] ?? cards.data[0];
  const { iOwePaise: owe, owedToMePaise: owed } = people.data;
  const saved = goals.data.reduce((s, g) => s + g.savedPaise, 0), perMonth = goals.data.reduce((s, g) => s + g.perMonthPaise, 0);
  const limits = budgets.data.filter((b) => b.hasLimit);
  return (
    <div className="screen">
      <h1 className="title">Plan</h1>
      {items.length > 0 ? <>
        <section className="card">
          <h2 className="card-label">To pay in the next 30 days</h2>
          <Amt block className={`big ${rupees(total).length > 8 ? 'long' : 'mid'}`}>{rupees(total)}</Amt>
          <div className="card-line card-part"><span>You have <Amt>{rupees(have)}</Amt></span><span>{short ? <><Amt>{rupees(short)}</Amt> short</> : have < total ? 'Enough with your income' : 'Enough to pay all'}</span></div>
        </section>
        <section>
          <h2 className="title">Pay next</h2>
          <DueList items={items} withDate />
        </section>
      </> : (
        <div className="glass empty">
          <div className="label">Nothing to pay in the next 30 days</div>
          <p className="soft">Add your rent, recharge, EMI or card once. I show it here and remind you before the last day.</p>
          <div className="chips mt"><Link to="/plan/bills/new" className="chip small on">Add a bill</Link><Link to="/plan/loans/new" className="chip small">Add an EMI</Link><Link to="/plan/cards/new" className="chip small">Add a card</Link></div>
        </div>
      )}
      <section>
        <h2 className="title">What you pay</h2>
        <RowList rows={[
          { to: '/plan/loans', icon: 'loan', name: 'Loans and EMIs', text: loans.data.open[0] ? <EmiLine loan={loans.data.open[0]} /> : 'Track an EMI, or check a new one', paise: loans.data.open.length ? whole(loans.data.leftPaise) : undefined },
          { to: '/plan/cards', icon: 'credit-card', name: 'Credit cards', text: card ? <CardLine card={card} /> : 'What you owe and when to pay', paise: cards.data.length ? cards.data.reduce((s, c) => s + Math.max(0, c.owedPaise), 0) : undefined },
          { to: '/plan/bills', icon: 'bills', name: 'Bills and salary', text: bill ? `${bill.name}, ${inDays(bill.inDays)}` : 'Rent, recharge, salary' },
          { to: '/investments/sips', icon: 'sip', name: 'Monthly SIPs', text: sips.data.items.length ? <><Amt>{rupees(sips.data.perMonthPaise)}</Amt> a month, {inDays(sips.data.items[0]!.inDays)}</> : 'Funds you buy every month' },
          { to: '/plan/people', icon: 'family', name: 'Lent and borrowed', text: owe ? 'You owe them' : owed ? 'They owe you' : 'All settled', paise: owe || owed || undefined },
        ]} />
      </section>
      <section>
        <h2 className="title">What you save for</h2>
        <RowList rows={[
          { to: '/plan/goals', icon: 'gift', name: 'Goals', text: goals.data.length ? perMonth ? <>Save <Amt>{rupees(perMonth)}</Amt> a month</> : 'All reached' : 'A bike, a trip, an emergency fund', paise: goals.data.length ? saved : undefined },
          { to: '/plan/year', icon: 'trip', name: 'Big costs this year', text: year.data.perMonthPaise ? <>Save <Amt>{rupees(year.data.perMonthPaise)}</Amt> a month</> : 'Festivals, insurance, trips', paise: year.data.totalPaise || undefined },
        ]} />
      </section>
      <section>
        <h2 className="title">Before you spend</h2>
        <RowList rows={[
          { to: '/plan/afford', icon: 'shopping', name: 'Can I afford this?', text: 'What is really free to spend' },
          { to: '/plan/loans/check', icon: 'calculator', name: 'Can I take this EMI?', text: 'The real rate, and your month' },
          { to: '/budgets', icon: 'food', name: 'Budgets', text: limits.length ? `${limits.filter((b) => b.leftPaise < 0).length || 'None'} over the limit` : 'A limit for food, travel, fun' },
        ]} />
      </section>
      <BottomBar current="/plan" />
    </div>
  );
}
