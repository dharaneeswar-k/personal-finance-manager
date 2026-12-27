import { Link } from 'react-router';
import { rupees } from '../lib/money';
import type { Budget } from '../lib/plan';
import { Icon } from './Icon';
import { Amt } from './ui';

const under = (b: Budget) => (!b.hasLimit ? `${rupees(b.spentPaise)} spent` : b.leftPaise < 0 ? `${rupees(-b.leftPaise)} over` : `${rupees(b.leftPaise)} left`);

/** The budget tiles of the approved Home screen. Also used on Plan. */
export function BudgetTiles({ budgets }: { budgets: Budget[] }) {
  return (
    <div className="tiles">
      {budgets.map((b) => (
        <Link key={b.categoryId} to={`/budget/${b.categoryId}`} className="glass tile">
          <Icon name={b.icon} />
          <span className="tile-name">{b.category}</span>
          <Amt className="block soft">{under(b)}</Amt>
          <span className="tile-bar"><span style={{ width: `${b.barPercent}%`, background: b.colour }} /></span>
        </Link>
      ))}
      <Link to="/budget/new" className="add-tile"><Icon name="line-add" />Add budget</Link>
    </div>
  );
}
