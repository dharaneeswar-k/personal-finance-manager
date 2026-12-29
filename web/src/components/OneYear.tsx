import { useState, type ReactNode } from 'react';
import { daysBetween, fullDay, shortDay } from '../lib/dates';
import { whole } from '../lib/invest';
import { rupees, signed } from '../lib/money';
import { useYearAhead, type YearAhead } from '../lib/report';
import { RowList } from './RowList';
import { Amt, Wait } from './ui';
import { WorthLine } from './WorthLine';

/** What he will have in one year if he goes on like this. A calculation, so every part of it can be opened. */
export function OneYear() {
  const year = useYearAhead();
  return (
    <section>
      <h2 className="title">In one year</h2>
      {!year.data ? <div className="mt"><Wait error={year.error} retry={() => year.refetch()} /></div> : year.data.ready ? <Sum y={year.data} /> : <>
        <RowList rows={[
          ...(year.data.needsSalary ? [{ to: '/plan/bills/new?salary=1', icon: 'income', name: 'Add your salary', text: 'How much, and which day' }] : []),
          ...(year.data.needsLimit ? [{ to: '/settings/limit', icon: 'undiyal', name: 'Set your daily limit', text: 'What you can spend in a day' }] : []),
        ]} />
        <p className="note">Then I can show what you will have one year from now.{year.data.needsLimit && ' After 4 weeks of entries I use your real spending.'}</p>
      </>}
    </section>
  );
}

function Sum({ y }: { y: Extract<YearAhead, { ready: true }> }) {
  const [open, setOpen] = useState(false);
  const month = whole(y.savedPerMonthPaise);
  const aDay = rupees(whole(y.spendingPaise / daysBetween(y.from, y.until)));
  const rows: [string, ReactNode, number][] = [
    ['Money in', y.income.names.join(', '), y.income.amountPaise],
    ...(y.bills.amountPaise ? [['Bills', y.bills.names.join(', '), -y.bills.amountPaise] as [string, ReactNode, number]] : []),
    ...(y.loans?.amountPaise ? [['Loan interest', `Only the interest: ${y.loans.names.join(', ')}`, -y.loans.amountPaise] as [string, ReactNode, number]] : []),
    ...(y.costs.amountPaise ? [['Big costs', y.costs.names.join(', '), -y.costs.amountPaise] as [string, ReactNode, number]] : []),
    ['Other spending', <><Amt>{aDay}</Amt> a day, {y.weeks ? `last ${y.weeks} weeks` : 'your limit'}</>, -y.spendingPaise],
    ...(y.interestPaise ? [['Interest', 'From your fixed deposits', y.interestPaise] as [string, ReactNode, number]] : []),
  ];
  return (
    <>
      <div className="glass thing mt">
        <WorthLine ahead label="The next 12 months" day={(d) => (d === y.from ? 'Today' : `If you go on like this, on ${fullDay(d)}`)} line={[{ date: y.from, amountPaise: y.nowPaise }, ...y.line]}>
          {month !== 0 && <p className="soft">You {month > 0 ? 'keep' : 'lose'} about <Amt className="strong dark">{rupees(Math.abs(month))}</Amt> a month.</p>}
        </WorthLine>
        <button type="button" className="link" aria-expanded={open} onClick={() => setOpen(!open)}>{open ? 'Hide the sum' : 'How I get this'}</button>
      </div>
      {open && <>
        <div className="glass list mt">
          <Line name="You have now" text="Own, minus owe" amount={rupees(y.nowPaise)} />
          {rows.map(([name, text, paise]) => <Line key={name} name={name} text={text} amount={signed(paise)} />)}
          <Line name="In one year" text={shortDay(y.until)} amount={rupees(y.thenPaise)} />
        </div>
        {y.oneTime.length > 0 && <p className="note">Big one-time buys are not counted again: {y.oneTime.map((o, i) => <span key={i}>{i > 0 && ', '}{o.name} <Amt>{rupees(o.amountPaise)}</Amt></span>)}.</p>}
        {y.pricedPaise > 0 && <p className="note">Stocks, funds and gold stay at today's price, <Amt>{rupees(whole(y.pricedPaise))}</Amt>. Nobody knows their price in a year.</p>}
        {y.goalsPaise > 0 && <p className="note">Your goals for this year cost <Amt>{rupees(y.goalsPaise)}</Amt>. If you buy them, you have that much less.</p>}
      </>}
    </>
  );
}

const Line = ({ name, text, amount }: { name: string; text: ReactNode; amount: string }) => (
  <div><span className="cut"><span className="block label">{name}</span><span className="block soft cut">{text}</span></span><Amt className="list-amount">{amount}</Amt></div>
);
