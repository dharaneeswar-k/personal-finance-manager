import { Link } from 'react-router';
import { Icon } from '../../components/Icon';
import { RowList } from '../../components/RowList';
import { Amt, BackHeader, BottomBar, Wait } from '../../components/ui';
import { dayMonth, dayShort, nth } from '../../lib/dates';
import { useSips, whole, type SipLine } from '../../lib/invest';
import { rupees, signed } from '../../lib/money';
import { inDays } from '../../lib/plan';
import { SipDone } from './SipDone';

/** Every SIP he has: how much a month, what comes next, and what each one is worth. */
export function Sips() {
  const sips = useSips();
  if (!sips.data) return <div className="screen"><BackHeader title="Monthly SIPs" /><Wait error={sips.error} retry={() => sips.refetch()} /><BottomBar current="/worth" /></div>;
  const { items, perMonthPaise: month } = sips.data;
  const calculator = <RowList rows={[{ to: `/investments/sip-calculator${month ? `?amount=${month / 100}` : ''}`, icon: 'calculator', name: 'SIP calculator', text: month ? 'What this can become' : 'What a SIP can become' }]} />;
  if (!items.length) {
    return (
      <div className="screen">
        <BackHeader title="Monthly SIPs" />
        <div className="glass empty">
          <div className="label">No SIP yet</div>
          <p className="soft">Add a fund that you buy every month. I remind you on the day and count what it is worth.</p>
        </div>
        <Link to="/investments/add/sip" className="wide">Add a SIP</Link>
        {calculator}
        <BottomBar current="/worth" />
      </div>
    );
  }
  const next = items.find((s) => s.inDays > 0);
  const putIn = items.reduce((sum, s) => sum + s.putInPaise, 0), profit = whole(items.reduce((sum, s) => sum + s.valuePaise, 0) - putIn);
  return (
    <div className="screen">
      <BackHeader title="Monthly SIPs"><Link className="glass round" to="/investments/add/sip" aria-label="Add a SIP"><Icon name="line-add" size={24} /></Link></BackHeader>
      <section className="card">
        <h2 className="card-label">You invest each month</h2>
        <Amt block className={`big ${rupees(month).length > 9 ? 'long' : 'mid'}`}>{rupees(month)}</Amt>
        <div className="card-line card-part"><span>{items.length} {items.length === 1 ? 'SIP' : 'SIPs'}</span>{next && <span>Next {inDays(next.inDays)}, {dayShort(next.nextDue)}</span>}</div>
        {putIn > 0 && <div className="card-line"><span>Put in <Amt>{rupees(whole(putIn))}</Amt></span><span>{profit < 0 ? 'Loss' : 'Profit'} <Amt>{signed(profit)}</Amt></span></div>}
      </section>
      {items.filter((s) => s.inDays <= 0).map((s) => <SipDone key={s.id + s.nextDue} id={s.id} sip={s} fund={s.name} />)}
      <section>
        <h2 className="title">Your SIPs</h2>
        <div className="stack mt">{items.map((s) => <One key={s.id} sip={s} />)}</div>
      </section>
      <section>
        <h2 className="title">Look ahead</h2>
        {calculator}
      </section>
      <BottomBar current="/worth" />
    </div>
  );
}

function One({ sip: s }: { sip: SipLine }) {
  const gain = whole(s.valuePaise - s.putInPaise);
  return (
    <Link to={`/investments/${s.id}`} className="glass thing">
      <span className="between label"><span>{s.name}</span><Amt>{rupees(s.amountPaise)}</Amt></span>
      <span className="between soft"><span>On the {nth(s.day)}, from {s.account}</span><span>{inDays(s.inDays)}</span></span>
      {s.putInPaise > 0 && <span className="between soft under"><span>Worth <Amt className="strong dark">{rupees(whole(s.valuePaise))}</Amt></span><Amt className={`strong ${gain < 0 ? 'loss' : 'in'}`}>{signed(gain)}</Amt></span>}
      {s.needsPaise !== null && <span className="block error under">{s.account} has <Amt>{rupees(s.accountPaise)}</Amt>. <Amt>{rupees(s.needsPaise)}</Amt> is needed by {dayMonth(s.nextDue)}.</span>}
    </Link>
  );
}
