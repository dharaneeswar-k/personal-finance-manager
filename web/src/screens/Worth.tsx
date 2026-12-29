import { OneYear } from '../components/OneYear';
import { RowList, type RowItem } from '../components/RowList';
import { WorthLine } from '../components/WorthLine';
import { Amt, BottomBar, Wait } from '../components/ui';
import { useAccounts } from '../lib/data';
import { fullDay } from '../lib/dates';
import { useSips, whole } from '../lib/invest';
import { rupees, signed } from '../lib/money';
import { useGoals } from '../lib/plan';
import { useNetWorth } from '../lib/report';

const ICONS = { BANK: 'bank', WALLET: 'phone', CASH: 'cash', CARD: 'credit-card', INVESTMENT: 'stocks' };

/** What he owns, minus what he owes, and where each part is. */
export function Worth() {
  const worth = useNetWorth();
  const accounts = useAccounts();
  const goals = useGoals();
  const sips = useSips();
  if (!worth.data || !accounts.data || !goals.data || !sips.data) {
    const all = [worth, accounts, goals, sips];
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
    ...(w.loansPaise ? [{ to: '/plan/loans', icon: 'loan', name: 'Loans', text: 'Left to pay back', paise: whole(w.loansPaise) }] : []),
    ...(w.iOwePaise ? [{ to: '/plan/people', icon: 'family', name: 'You owe friends', text: 'Lent and borrowed', paise: whole(w.iOwePaise) }] : []),
  ];
  const minus = money.reduce((s, a) => s + Math.max(0, -a.balancePaise), 0) + w.iOwePaise + (w.loansPaise ?? 0);
  const change = whole(w.monthPaise ?? 0), grown = whole(w.monthGrowthPaise ?? 0);
  const saved = goals.data.reduce((s, g) => s + g.savedPaise, 0), perMonth = goals.data.reduce((s, g) => s + g.perMonthPaise, 0);
  const big = rupees(whole(w.totalPaise));
  return (
    <div className="screen">
      <h1 className="title">Net worth</h1>
      <section className="card">
        <h2 className="card-label">What you own, minus what you owe</h2>
        <Amt block className={`big ${big.length > 8 ? 'long' : 'mid'}`}>{big}</Amt>
        {(change !== 0 || grown !== 0) && <div className="card-line card-part"><span>{change === 0 ? 'The same as at the start of this month' : <><Amt>{rupees(Math.abs(change))}</Amt> {change > 0 ? 'more' : 'less'} this month</>}</span></div>}
        {grown !== 0 && <div className="card-line"><span>Savings <Amt>{signed(change - grown)}</Amt></span><span>Investments <Amt>{signed(grown)}</Amt></span></div>}
      </section>
      <div className="halves">
        <Side name="You own" paise={w.totalPaise + minus} to="own" />
        <Side name="You owe" paise={minus} to="owe" />
      </div>
      {w.line.length > 1 && <section><h2 className="title">Till now</h2><div className="glass thing mt"><WorthLine line={w.line} label="Your net worth till now" day={(d) => (d === w.line.at(-1)!.date ? 'Today' : fullDay(d))} /></div></section>}
      <OneYear />
      <section id="own"><h2 className="title">You own</h2><RowList rows={own} /></section>
      <section id="owe"><h2 className="title">You owe</h2>{owe.length > 0 ? <RowList rows={owe} /> : <p className="soft under">Nothing. No card bill, no EMI, no loan from a friend.</p>}</section>
      <section>
        <h2 className="title">Saving for</h2>
        <RowList rows={[{ to: '/plan/goals', icon: 'gift', name: 'Goals', text: goals.data.length ? perMonth ? <>Save <Amt>{rupees(perMonth)}</Amt> a month</> : 'All reached' : 'A bike, a trip, an emergency fund', paise: goals.data.length ? saved : undefined },
          { to: '/investments/sips', icon: 'sip', name: 'Monthly SIPs', text: sips.data.items.length ? <><Amt>{rupees(sips.data.perMonthPaise)}</Amt> a month</> : 'Funds you buy every month' }]} />
        <p className="note">Goal money is still in your banks, so it is not counted twice.</p>
      </section>
      <BottomBar current="/worth" />
    </div>
  );
}

/** The two sides of the sum. A tap goes to its list, further down. */
const Side = ({ name, paise, to }: { name: string; paise: number; to: string }) => (
  <button type="button" className="glass account side" onClick={() => document.getElementById(to)?.scrollIntoView({ behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth' })}>
    <span className="block account-name">{name}</span>
    <Amt block className={`account-balance${rupees(whole(paise)).length > 9 ? ' long' : ''}`}>{rupees(whole(paise))}</Amt>
  </button>
);
