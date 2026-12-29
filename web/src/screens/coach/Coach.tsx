import { Link } from 'react-router';
import { RowList } from '../../components/RowList';
import { Amt, BottomBar, Wait } from '../../components/ui';
import { chance, useCoach, type Month, type Page } from '../../lib/coach';
import { dayMonth } from '../../lib/dates';
import { whole } from '../../lib/invest';
import { rupees } from '../../lib/money';
import { cardSize } from '../payday/PayDay';
import { AskBox } from './AskBox';
import { TipCard } from './pieces';

/** He opens it and sees three things: will my money last, what should I do first, and a box to ask anything. */
export function Coach() {
  const coach = useCoach<Page>();
  const d = coach.data;
  return (
    <div className="screen">
      <h1 className="title">Money coach</h1>
      {!d ? <Wait error={coach.error} retry={() => coach.refetch()} /> : <>
        <Ahead m={d.month} />
        {d.tips.length > 0 && <section>
          <div className="row"><h2 className="title">Do this first</h2>{d.moreTips > 0 && <Link to="/coach/tips" className="link row">{d.moreTips} more</Link>}</div>
          <div className="glass list tips mt">{d.tips.map((t, i) => <TipCard key={t.key} tip={t} start={i === 0} />)}</div>
        </section>}
        <AskBox />
        <section>
          <h2 className="title">About you</h2>
          <RowList rows={[
            { to: '/coach/health', icon: 'health', name: 'Money health', text: d.health.known ? `${d.health.good} of ${d.health.known} are good` : 'What I still need to know' },
            { to: '/coach/week', icon: 'calendar', name: 'My week', text: <WeekText w={d.week} /> },
            { to: '/coach/learned', icon: 'study', name: 'What I learned', text: d.habits[0]?.title ?? (d.weeks ? `From ${d.weeks} ${d.weeks === 1 ? 'week' : 'weeks'} of entries` : 'It starts after 1 week of entries') },
            { to: '/coach/why', icon: 'bills', name: 'Why more, why less', text: 'What changed in your spending' },
            { to: '/coach/save', icon: 'cash', name: 'Where can I save?', text: 'You, next to your cheaper weeks' },
          ]} />
        </section>
        <section>
          <h2 className="title">Try it with numbers</h2>
          <RowList rows={[
            { to: '/coach/what-if', icon: 'calculator', name: 'What if?', text: 'No salary, a new EMI, higher prices' },
            { to: '/coach/challenge', icon: 'gift', name: 'One week challenge', text: d.challenge ? d.challenge.title : d.won ? `You won ${d.won}` : 'A small goal for 7 days' },
            { to: '/coach/goals', icon: 'trip', name: 'When do I reach my goals?', text: 'At the speed you save now' },
            { to: '/plan/afford', icon: 'shopping', name: 'Can I afford this?', text: 'What is really free to spend' },
            { to: '/plan/loans/check', icon: 'loan', name: 'Can I take this EMI?', text: 'The real rate, and your month' },
          ]} />
        </section>
        <p className="soft">I count with your own entries, inside this app. Nothing about you is sent to anyone. I never say which stock or fund to buy.</p>
      </>}
      <BottomBar current="/coach" />
    </div>
  );
}

function WeekText({ w }: { w: Page['week'] }) {
  const less = w.beforePaise === null ? 0 : w.beforePaise - w.spentPaise;
  return <><Amt>{rupees(w.spentPaise)}</Amt> so far{less !== 0 && <>, <Amt>{rupees(Math.abs(less))}</Amt> {less > 0 ? 'less' : 'more'}</>}</>;
}

/** Will it last until the salary? The first number of the page, and the range when his own days are known. */
function Ahead({ m }: { m: Month }) {
  if (m.from === 'NOTHING' && m.aDayPaise <= 0) return (
    <section className="card">
      <h2 className="card-label">I am still learning</h2>
      <div className="big mid">{Math.min(m.weeks, m.weeksNeeded)} of {m.weeksNeeded} weeks</div>
      <div className="card-part card-lines"><span>First your salary, your balances and a daily limit. After {m.weeksNeeded} weeks of entries I know your real days.</span></div>
    </section>
  );
  const end = m.ends ? whole(m.ends.middlePaise) : m.aDayPaise;
  const big = rupees(end);
  const risk = m.goes.find((g) => g.chance !== null && g.chance < 90);
  const sure = m.goes[0];
  return (
    <Link to="/coach/ahead" className="card">
      <h2 className="card-label">{m.ends ? <>Left on {dayMonth(m.until)}{m.toSalary ? ', before your salary' : ''}</> : <>You can spend each day until {dayMonth(m.until)}</>}</h2>
      <Amt block className={cardSize(big)}>{m.from === 'DAYS' ? <span className="near">about</span> : null}{big}</Amt>
      <div className="card-part card-lines">
        {m.from === 'DAYS' && <div className="row"><span>Most likely</span><Amt>{rupees(whole(m.ends!.lowPaise))} to {rupees(whole(m.ends!.highPaise))}</Amt></div>}
        {m.from === 'DAYS' && m.safe !== null && <div className="row"><span className="cut">{risk ?? sure ? `Enough for ${(risk ?? sure)!.name}` : 'It lasts'}</span><b>{chance(risk ? risk.chance! : sure?.chance ?? m.safe)}</b></div>}
        {m.from === 'LIMIT' && <div className="row"><span>With your daily limit</span><Amt>{rupees(m.limitPaise)} a day</Amt></div>}
        {m.from !== 'DAYS' && <div className="row"><span>I am still learning</span><b>{Math.min(m.weeks, m.weeksNeeded)} of {m.weeksNeeded} weeks</b></div>}
      </div>
    </Link>
  );
}
