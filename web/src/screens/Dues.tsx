import { Link } from 'react-router';
import { DueList } from '../components/DueList';
import { RowList } from '../components/RowList';
import { Amt, BottomBar, Wait } from '../components/ui';
import { useCards } from '../lib/cards';
import { useDues } from '../lib/dues';
import { useSips, whole } from '../lib/invest';
import { rupees } from '../lib/money';
import { useLoans } from '../lib/loans';
import { inDays, useBills, usePeople, useYear } from '../lib/plan';
import { EmiLine } from './loans/Loans';
import { CardLine } from './plan/Cards';

/** Everything he has to pay, in one place. */
export function Dues() {
  const dues = useDues();
  const bills = useBills();
  const cards = useCards();
  const people = usePeople();
  const year = useYear();
  const sips = useSips();
  const loans = useLoans();
  if (!dues.data || !bills.data || !cards.data || !people.data || !year.data || !sips.data || !loans.data) {
    const all = [dues, bills, cards, people, year, sips, loans];
    return <div className="screen"><h1 className="title">Dues</h1><Wait error={all.find((q) => q.error)?.error} retry={() => all.forEach((q) => q.refetch())} /><BottomBar current="/dues" /></div>;
  }
  const { items, totalPaise: total, havePaise: have, shortPaise: short } = dues.data;
  const bill = bills.data[0];
  // The card whose bill comes first, else the first card.
  const card = cards.data.filter((c) => c.details?.bill.openPaise).sort((a, b) => a.details!.bill.inDays - b.details!.bill.inDays)[0] ?? cards.data[0];
  const { iOwePaise: owe, owedToMePaise: owed } = people.data;
  return (
    <div className="screen">
      <h1 className="title">Dues</h1>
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
        <h2 className="title">All dues</h2>
        <RowList rows={[
          { to: '/plan/loans', icon: 'loan', name: 'Loans and EMIs', text: loans.data.open[0] ? <EmiLine loan={loans.data.open[0]} /> : 'Track an EMI, or check a new one', paise: loans.data.open.length ? whole(loans.data.leftPaise) : undefined },
          { to: '/plan/cards', icon: 'credit-card', name: 'Credit cards', text: card ? <CardLine card={card} /> : 'What you owe and when to pay', paise: cards.data.length ? cards.data.reduce((s, c) => s + Math.max(0, c.owedPaise), 0) : undefined },
          { to: '/plan/bills', icon: 'bills', name: 'Bills and salary', text: bill ? `${bill.name}, ${inDays(bill.inDays)}` : 'Rent, recharge, salary' },
          { to: '/investments/sips', icon: 'sip', name: 'Monthly SIPs', text: sips.data.items.length ? <><Amt>{rupees(sips.data.perMonthPaise)}</Amt> a month, {inDays(sips.data.items[0]!.inDays)}</> : 'Funds you buy every month' },
          { to: '/plan/people', icon: 'family', name: 'Lent and borrowed', text: owe ? 'You owe them' : owed ? 'They owe you' : 'All settled', paise: owe || owed || undefined },
          { to: '/plan/year', icon: 'trip', name: 'Big costs this year', text: year.data.perMonthPaise ? <>Save <Amt>{rupees(year.data.perMonthPaise)}</Amt> a month</> : 'Festivals, insurance, trips', paise: year.data.totalPaise || undefined },
        ]} />
      </section>
      <BottomBar current="/dues" />
    </div>
  );
}
