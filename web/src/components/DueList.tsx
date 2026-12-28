import { Link } from 'react-router';
import { dueDay, dueText, payLink, type Due } from '../lib/dues';
import { rupees } from '../lib/money';
import { Icon } from './Icon';
import { Amt } from './ui';

/** What to pay next, on Home and on Dues. withDate: also the day itself. */
export function DueList({ items, withDate }: { items: Due[]; withDate?: boolean }) {
  return (
    <div className="glass list mt">
      {items.map((d) => (
        <Link key={d.kind + d.id + d.date} to={payLink(d)} className="pic-row">
          <Icon name={d.icon} />
          <span className="grow">
            <span className="block label cut">{d.name}</span>
            <span className={`block soft cut${d.inDays < 0 ? ' loss' : ''}`}>{withDate ? dueDay(d) : dueText(d)}</span>
          </span>
          <Amt className="list-amount">{rupees(d.amountPaise)}</Amt>
          <Icon name="line-chevron" />
        </Link>
      ))}
    </div>
  );
}
