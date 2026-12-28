import type { ReactNode } from 'react';
import { Link } from 'react-router';
import { rupees } from '../lib/money';
import { Icon } from './Icon';
import { Amt } from './ui';

export type RowItem = { to: string; icon: string; name: string; text: ReactNode; paise?: number };

/** Rows with a picture that open another screen. */
export function RowList({ rows }: { rows: RowItem[] }) {
  return (
    <div className="glass list mt">
      {rows.map((r) => (
        <Link key={r.to} to={r.to} className="pic-row">
          <Icon name={r.icon} />
          <span className="grow"><span className="block label cut">{r.name}</span><span className="block soft cut">{r.text}</span></span>
          {r.paise !== undefined && <Amt className="list-amount">{rupees(r.paise)}</Amt>}
          <Icon name="line-chevron" />
        </Link>
      ))}
    </div>
  );
}
