import { Link } from 'react-router';
import { Amt, BackHeader, Wait } from '../../components/ui';
import { useCoach, type GoalPaces } from '../../lib/coach';
import { fullDay } from '../../lib/dates';
import { whole } from '../../lib/invest';
import { rupees } from '../../lib/money';

/** Each goal at the speed he really saves, next to the day he wants it. */
export function GoalsPage() {
  const goals = useCoach<GoalPaces>('goals');
  const g = goals.data;
  if (!g) return <div className="screen"><BackHeader title="When do I reach it?" /><Wait error={goals.error} retry={() => goals.refetch()} /></div>;
  const open = g.goals.filter((x) => x.savedPaise < x.targetPaise), need = open.reduce((s, x) => s + x.needsPaise, 0);
  return (
    <div className="screen">
      <BackHeader title="When do I reach it?" />
      {!g.goals.length && <div className="glass empty"><div className="label">You have no goal yet</div><p className="soft">Add one with an amount and a day. Then I tell you if you are on time.</p><Link to="/plan/goals/new" className="wide mt">Add a goal</Link></div>}
      {open.length > 0 && <div className="glass list">
        <div><span className="soft">Your goals need in a month</span><Amt className="list-amount">{rupees(whole(need))}</Amt></div>
        <div><span className="soft">You have left over in a month</span>{g.leftOverPaise === null ? <span className="soft">Not known yet</span> : <Amt className={`list-amount${g.leftOverPaise < need ? ' loss' : ''}`}>{rupees(whole(g.leftOverPaise))}</Amt>}</div>
      </div>}
      {g.goals.map((x) => {
        const done = x.savedPaise >= x.targetPaise;
        return (
          <Link key={x.id} to={`/plan/goals/${x.id}`} className="glass thing">
            <span className="row"><span className="label">{x.name}</span><Amt className="label">{rupees(x.targetPaise)}</Amt></span>
            <span className="thing-bar" aria-hidden="true"><span style={{ width: `${Math.min(100, (x.savedPaise / x.targetPaise) * 100)}%`, background: '#6A44D6' }} /></span>
            <span className="block soft under"><Amt>{rupees(x.savedPaise)}</Amt> put aside</span>
            <span className="block label under">{done ? 'You have it' : x.on ? `At your speed: ${fullDay(x.on)}` : 'Nothing goes in now'}</span>
            {!done && <span className="block soft">You want it on {fullDay(x.wanted)}. {x.late ? <>For that it needs <Amt>{rupees(whole(x.needsPaise))}</Amt> a month, you put in <Amt>{rupees(whole(x.perMonthPaise))}</Amt>.</> : 'You are on time.'}</span>}
          </Link>
        );
      })}
    </div>
  );
}
