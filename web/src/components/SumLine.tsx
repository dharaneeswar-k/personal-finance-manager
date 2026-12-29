import type { ReactNode } from 'react';
import { Amt } from './ui';

/** One line of a sum: its name, where it comes from, and the amount. */
export const SumLine = ({ name, text, amount, bad }: { name: ReactNode; text?: ReactNode; amount: string; bad?: boolean }) => (
  <div className="row"><span className="cut"><span className="block label cut">{name}</span>{text && <span className="block soft cut">{text}</span>}</span><Amt className={`list-amount${bad ? ' loss' : ''}`}>{amount}</Amt></div>
);
