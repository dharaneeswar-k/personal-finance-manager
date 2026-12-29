import { Link } from 'react-router';
import { Icon } from '../../components/Icon';
import { RowList } from '../../components/RowList';
import { Amt, BackHeader, Wait } from '../../components/ui';
import { monthName, shortDay } from '../../lib/dates';
import { whole } from '../../lib/invest';
import { useLoans, type Loan } from '../../lib/loans';
import { rupees } from '../../lib/money';
import { inDays } from '../../lib/plan';

/** All his loans: what they cost each month, what is left, and when he is free of them. */
export function Loans() {
  const loans = useLoans();
  if (!loans.data) return <div className="screen"><BackHeader title="Loans and EMIs" /><Wait error={loans.error} retry={() => loans.refetch()} /></div>;
  const { open, over, perMonthPaise: month, leftPaise: left, freeOn } = loans.data;
  return (
    <div className="screen">
      <BackHeader title="Loans and EMIs"><Link to="/plan/loans/new" className="glass round" aria-label="Add a loan"><Icon name="line-plus" /></Link></BackHeader>
      {open.length > 0 && <section className="card">
        <h2 className="card-label">{open.length === 1 ? 'Your EMI each month' : `Your ${open.length} EMIs each month`}</h2>
        <Amt block className={`big ${rupees(month).length > 8 ? 'long' : 'mid'}`}>{rupees(month)}</Amt>
        <div className="fd-line">
          <div><div className="card-small">Left to pay back</div><Amt block className="card-value">{rupees(whole(left))}</Amt></div>
          <div><div className="card-small">Free of loans</div><div className="card-value">{monthName(freeOn!)}</div></div>
        </div>
      </section>}
      {open.map((l) => <LoanCard key={l.id} loan={l} />)}
      {!open.length && <div className="glass empty"><div className="label">{over.length ? 'All your loans are paid' : 'No loans yet'}</div><p className="soft">Add a phone EMI, a bike loan or a home loan. I show what is left, remind you before each EMI, and show how to finish it earlier.</p></div>}
      <Link to="/plan/loans/new" className="wide row centre">Add a loan</Link>
      <section>
        <h2 className="title">Before you decide</h2>
        <RowList rows={[
          { to: '/plan/loans/check', icon: 'calculator', name: 'Can I take this EMI?', text: 'EMI, real rate, and your month' },
          { to: '/plan/loans/no-cost', icon: 'shopping', name: 'Is no-cost EMI free?', text: 'See what it really costs' },
          ...(open.length > 1 ? [{ to: '/plan/loans/order', icon: 'loan', name: 'Which loan to close first?', text: 'With some extra each month' }] : []),
        ]} />
      </section>
      {over.length > 0 && <section>
        <h2 className="title">Finished</h2>
        <RowList rows={over.map((l) => ({ to: `/plan/loans/${l.id}`, icon: l.icon, name: l.name, text: `Paid off on ${shortDay(l.overOn!)}`, paise: l.amountPaise }))} />
      </section>}
    </div>
  );
}

function LoanCard({ loan: l }: { loan: Loan }) {
  const next = l.next!;
  return (
    <Link to={`/plan/loans/${l.id}`} className="glass thing">
      <span className="pic-row">
        <Icon name={l.icon} />
        <span className="grow"><span className="block label cut">{l.name}</span><EmiLine loan={l} /></span>
        <span className="list-end"><Amt className="block list-amount">{rupees(whole(l.leftPaise))}</Amt><span className="block soft">left</span></span>
      </span>
      <span className="thing-bar"><span style={{ width: `${l.barPercent}%`, background: '#6A44D6' }} /></span>
      <span className="row soft under"><span>{l.paid} of {l.total} paid</span><span>{next.number === l.total ? 'The last one' : `Ends ${monthName(l.endsOn)}`}</span></span>
    </Link>
  );
}

/** The next EMI in one line. */
export function EmiLine({ loan: { next } }: { loan: Loan }) {
  if (!next) return <span className="block soft">Paid off</span>;
  return <span className={`block soft cut${next.inDays < 0 ? ' loss' : ''}`}><Amt>{rupees(next.amountPaise)}</Amt> {inDays(next.inDays)}</span>;
}
