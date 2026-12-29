import { useState } from 'react';
import { Amt, BackHeader } from '../../components/ui';
import { indiaToday, shortDay } from '../../lib/dates';
import { whole } from '../../lib/invest';
import type { LoanDetail } from '../../lib/loans';
import { rupees } from '../../lib/money';
import { useThisLoan } from './LoanPage';

const taxYear = (day: string) => Number(day.slice(0, 4)) - (Number(day.slice(5, 7)) < 4 ? 1 : 0);

/** Every EMI, by tax year, as on the paper from the bank. */
export function LoanTable() {
  const { detail, instead } = useThisLoan('All EMIs');
  return detail ? <Years key={detail.loan.id} d={detail} /> : instead;
}

function Years({ d }: { d: LoanDetail }) {
  const now = taxYear(indiaToday());
  const [open, setOpen] = useState<number | null>(d.years.some((y) => y.from === now) ? now : null);
  return (
    <div className="screen">
      <BackHeader title="All EMIs" />
      <p className="soft">{d.loan.name}. Each year goes from April to March, as in the interest certificate of your bank.</p>
      <div className="glass list">
        {d.years.map((y) => (
          <div key={y.from} className="fold">
            <button type="button" className="pic-row" aria-expanded={open === y.from} onClick={() => setOpen(open === y.from ? null : y.from)}>
              <span className="grow"><span className="block label">{y.from} to {y.from + 1}</span><span className="block soft">Paid back <Amt>{rupees(whole(y.principalPaise))}</Amt></span></span>
              <span className="list-end"><Amt className="block list-amount">{rupees(whole(y.interestPaise))}</Amt><span className="block soft">interest</span></span>
            </button>
            {open === y.from && <Months d={d} year={y.from} />}
          </div>
        ))}
      </div>
      <a href={`/api/loans/${d.loan.id}/table.xlsx`} download className="wide">Save as an Excel sheet</a>
      <p className="soft">Counted by this app. Your bank can differ by a few rupees, because each bank rounds in its own way.</p>
    </div>
  );
}

const Months = ({ d, year }: { d: LoanDetail; year: number }) => (
  <div className="table fold-in"><table className="numbers">
    <thead><tr><th>Day</th><th>Interest</th><th>Paid back</th><th>Left</th></tr></thead>
    <tbody>{d.table.filter((m) => taxYear(m.due) === year).map((m) => (
      <tr key={m.number}><th scope="row">{shortDay(m.due).slice(0, -5)}{m.number <= d.loan.paid && <span className="block in">Paid</span>}</th><td><Amt>{rupees(whole(m.interest))}</Amt></td><td><Amt>{rupees(whole(m.principal))}</Amt></td><td><Amt>{rupees(whole(m.left))}</Amt></td></tr>
    ))}</tbody>
  </table></div>
);
