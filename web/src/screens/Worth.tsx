import { RowList, type RowItem } from '../components/RowList';
import { WorthLine } from '../components/WorthLine';
import { Amt, BottomBar, Wait } from '../components/ui';
import { useAccounts } from '../lib/data';
import { dayShort } from '../lib/dates';
import { whole } from '../lib/invest';
import { rupees } from '../lib/money';
import { useGoals } from '../lib/plan';
import { useNetWorth } from '../lib/report';

const ICONS = { BANK: 'bank', WALLET: 'phone', CASH: 'cash', CARD: 'credit-card', INVESTMENT: 'stocks' };

/** What he owns, minus what he owes, and where each part is. */
export function Worth() {
  const worth = useNetWorth();
  const accounts = useAccounts();
  const goals = useGoals();
  if (!worth.data || !accounts.data || !goals.data) {
    const all = [worth, accounts, goals];
    return <div className="screen"><h1 className="title">Net worth</h1><Wait error={all.find((q) => q.error)?.error} retry={() => all.forEach((q) => q.refetch())} /><BottomBar current="/worth" /></div>;
  }
  const w = worth.data;
  const money = accounts.data.filter((a) => a.active && a.type !== 'INVESTMENT');
  const row = (a: (typeof money)[number]): RowItem => ({ to: a.type === 'CARD' ? `/plan/cards/${a.id}` : `/history?account=${a.id}`, icon: ICONS[a.type], name: a.name, text: a.type === 'CARD' ? 'Credit card' : a.balancePaise < 0 ? 'Below zero. Is this right?' : a.type === 'CASH' ? 'In your hand' : 'In your account', paise: whole(Math.abs(a.balancePaise)) });
  const own: RowItem[] = [
    ...money.filter((a) => a.balancePaise > 0 || (a.balancePaise === 0 && a.type !== 'CARD')).map(row),
    { to: '/investments', icon: 'stocks', name: 'Investments', text: 'FD, stocks, gold', paise: whole(w.investmentsPaise) },
    ...(w.owedToMePaise ? [{ to: '/plan/people', icon: 'family', name: 'Friends owe you', text: 'Lent and borrowed', paise: whole(w.owedToMePaise) }] : []),
  ];
  const owe: RowItem[] = [
    ...money.filter((a) => a.balancePaise < 0).map(row),
    ...(w.iOwePaise ? [{ to: '/plan/people', icon: 'family', name: 'You owe friends', text: 'Lent and borrowed', paise: whole(w.iOwePaise) }] : []),
  ];
  const minus = money.reduce((s, a) => s + Math.max(0, -a.balancePaise), 0) + w.iOwePaise;
  const before = w.line.at(-2); // the last one is today, the others are the ends of earlier months
  const change = before ? whole(w.totalPaise - before.amountPaise) : 0;
  const saved = goals.data.reduce((s, g) => s + g.savedPaise, 0), perMonth = goals.data.reduce((s, g) => s + g.perMonthPaise, 0);
  const big = rupees(whole(w.totalPaise));
  return (
    <div className="screen">
      <h1 className="title">Net worth</h1>
      <section className="card">
        <h2 className="card-label">What you own, minus what you owe</h2>
        <Amt block className={`big ${big.length > 8 ? 'long' : 'mid'}`}>{big}</Amt>
        <div className="card-line card-part"><span>Own <Amt>{rupees(whole(w.totalPaise + minus))}</Amt></span><span>Owe <Amt>{rupees(whole(minus))}</Amt></span></div>
        {change !== 0 && <div className="card-line"><span><Amt>{rupees(Math.abs(change))}</Amt> {change > 0 ? 'more' : 'less'} than on {dayShort(before!.date)}</span></div>}
      </section>
      {w.line.length > 1 && <section><h2 className="title">Month by month</h2><div className="glass thing mt"><WorthLine line={w.line} /></div></section>}
      <section><h2 className="title">You own</h2><RowList rows={own} /></section>
      {owe.length > 0 && <section><h2 className="title">You owe</h2><RowList rows={owe} /></section>}
      <section>
        <h2 className="title">Saving for</h2>
        <RowList rows={[{ to: '/plan/goals', icon: 'gift', name: 'Goals', text: goals.data.length ? perMonth ? <>Save <Amt>{rupees(perMonth)}</Amt> a month</> : 'All reached' : 'A bike, a trip, an emergency fund', paise: goals.data.length ? saved : undefined }]} />
        <p className="note">Goal money is still in your banks, so it is not counted twice.</p>
      </section>
      <BottomBar current="/worth" />
    </div>
  );
}
