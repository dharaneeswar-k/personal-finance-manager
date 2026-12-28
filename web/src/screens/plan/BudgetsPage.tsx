import { BudgetTiles } from '../../components/BudgetTiles';
import { RowList } from '../../components/RowList';
import { SpendsHead } from '../../components/SpendsHead';
import { Amt, BottomBar, Wait } from '../../components/ui';
import { rupees } from '../../lib/money';
import { useBudgets } from '../../lib/plan';

export function BudgetsPage() {
  const budgets = useBudgets();
  if (!budgets.data) return <div className="screen"><SpendsHead /><Wait error={budgets.error} retry={() => budgets.refetch()} /><BottomBar current="/history" /></div>;
  const limited = budgets.data.filter((b) => b.hasLimit);
  const limit = limited.reduce((s, b) => s + b.limitPaise, 0);
  const spent = limited.reduce((s, b) => s + b.spentPaise, 0);
  const left = limit - spent;
  return (
    <div className="screen">
      <SpendsHead />
      {limited.length > 0 && (
        <section className="card">
          <h2 className="card-label">{left < 0 ? 'Over your budgets this month' : 'Left in your budgets'}</h2>
          <Amt block className={`big ${rupees(Math.abs(left)).length > 8 ? 'long' : 'mid'}`}>{rupees(Math.abs(left))}</Amt>
          <div className="card-bar"><div style={{ width: `${Math.min(100, Math.round((spent / limit) * 100))}%` }} /></div>
          <div className="card-line"><span><Amt>{rupees(spent)}</Amt> spent</span><span>Limit <Amt>{rupees(limit)}</Amt></span></div>
        </section>
      )}
      <section>
        <h2 className="title">This month</h2>
        {!limited.length && <p className="soft" style={{ marginTop: 4 }}>Tap one to set how much you want to spend in a month.</p>}
        <BudgetTiles budgets={budgets.data} />
      </section>
      <section>
        <h2 className="title">Before you buy</h2>
        <RowList rows={[{ to: '/plan/afford', icon: 'shopping', name: 'Can I afford this?', text: 'What is really free to spend' }]} />
      </section>
      <BottomBar current="/history" />
    </div>
  );
}
