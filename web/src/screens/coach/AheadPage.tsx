import { useState } from 'react';
import { Link } from 'react-router';
import { Icon } from '../../components/Icon';
import { RangeLine } from '../../components/RangeLine';
import { SumLine } from '../../components/SumLine';
import { Amt, BackHeader, Wait } from '../../components/ui';
import { chance, useCoach, type Guess, type Month } from '../../lib/coach';
import { dayMonth, dayShort } from '../../lib/dates';
import { whole } from '../../lib/invest';
import { rupees } from '../../lib/money';

const about = (paise: number) => rupees(whole(paise));

/** Every day until the salary, what comes and goes on it, and how often such a guess was right before. */
export function AheadPage() {
  const ahead = useCoach<{ month: Month; guesses: Guess[] }>('ahead');
  if (!ahead.data) return <div className="screen"><BackHeader title="Until your salary" /><Wait error={ahead.error} retry={() => ahead.refetch()} /></div>;
  const { month: m, guesses } = ahead.data;
  const goes = m.goes.reduce((s, g) => s + g.amountPaise, 0), comes = m.comes.reduce((s, g) => s + g.amountPaise, 0);
  const own = m.from === 'DAYS';
  return (
    <div className="screen">
      <BackHeader title={m.toSalary ? 'Until your salary' : 'The next days'} />
      {m.line.length > 1 ? <section className="glass thing">
        <RangeLine line={m.line} label="What you have on each day" note={(date) => {
          const here = [...m.comes.filter((c) => c.date === date).map((c) => ({ ...c, sign: '+' })), ...m.goes.filter((g) => g.date === date).map((g) => ({ ...g, sign: '−' }))];
          return here.length ? here.map((h) => <span key={h.kind + h.id}>{h.name} <Amt>{h.sign}{rupees(h.amountPaise)}</Amt> </span>) : 'Nothing to pay on this day';
        }} />
      </section> : <div className="glass empty"><div className="label">I need one thing first</div><p className="soft">Set your daily limit. Then I can show every day until {dayMonth(m.until)}.</p><Link to="/undiyal" className="wide mt">Set a daily limit</Link></div>}
      {!own && <p className="note">{m.weeksNeeded - m.weeks > 0 ? <>This counts your daily limit on every day. After {m.weeksNeeded} weeks of entries I use your real days, with chances. You have {m.weeks}.</> : 'This counts your daily limit on every day.'}</p>}

      <section>
        <h2 className="title">How I get this</h2>
        <div className="glass list mt">
          <SumLine name="You have" text="Banks, wallets and cash" amount={rupees(m.havePaise)} />
          {comes > 0 && <SumLine name="Comes" text={m.comes.map((c) => c.name).join(', ')} amount={`+${rupees(comes)}`} />}
          {goes > 0 && <SumLine name="To pay" text="Bills, EMIs, cards, SIPs, goals" amount={rupees(-goes)} />}
          {m.spends && <SumLine name="Your spending" text={own ? <><Amt>{about(m.usualADayPaise)}</Amt> on a usual day</> : <><Amt>{rupees(m.limitPaise)}</Amt> a day</>} amount={rupees(-m.spends.middlePaise)} />}
          {m.ends && <SumLine name="Left" text={dayMonth(m.until)} amount={rupees(m.ends.middlePaise)} bad={m.ends.middlePaise < 0} />}
        </div>
        <p className="note">{m.aDayPaise > 0 ? <>With <Amt className="strong dark">{rupees(m.aDayPaise)}</Amt> a day or less, it lasts on every day until {dayMonth(m.until)}.</> : `Some day until ${dayMonth(m.until)} is short, even if you spend nothing.`}{m.undiyalPaise > 0 && <> Your Undiyal, <Amt>{rupees(m.undiyalPaise)}</Amt>, is inside this money.</>}</p>
      </section>

      {m.goes.length > 0 && <section>
        <h2 className="title">Is there enough for it?</h2>
        <div className="glass list mt">
          {m.goes.map((g) => <div key={g.kind + g.id + g.date} className="pic-row"><Icon name={g.icon} /><span className="grow"><span className="block label cut">{g.name}</span><span className="block soft">{dayShort(g.date)}{g.chance !== null && <>, {chance(g.chance)}</>}</span></span><Amt className={`list-amount${g.chance !== null && g.chance < 90 ? ' loss' : ''}`}>{rupees(g.amountPaise)}</Amt></div>)}
        </div>
        {own && <p className="note">I play your last {m.weeks} weeks again, 2,000 times in another order. The number says in how many of 100 there is enough on that day.</p>}
      </section>}

      {own && m.checks > 0 && <Before m={m} guesses={guesses} />}
    </div>
  );
}

/** It guesses his old weeks as if they were not over, and shows the truth next to it. */
function Before({ m, guesses }: { m: Month; guesses: Guess[] }) {
  const [all, setAll] = useState(false);
  return (
    <section>
      <h2 className="title">Was I right before?</h2>
      <div className="glass thing mt">
        <p className="label">{m.right} of {m.checks} times your real spending was inside my range</p>
        <p className="soft under">I test myself on your old weeks, without looking at what came after. The aim is 8 of 10. My middle number was off by {m.offPercent}% in the usual case.</p>
      </div>
      <div className="glass list mt">
        {(all ? guesses : guesses.slice(0, 3)).map((g) => <div key={g.from + g.to}><span className="grow"><span className="block label">{dayShort(g.from)} to {dayShort(g.to)}</span><span className="block soft">I said <Amt>{about(g.lowPaise)} to {about(g.highPaise)}</Amt></span></span><span className="list-end"><Amt block className="list-amount">{about(g.realPaise)}</Amt><span className={g.right ? 'soft in' : 'soft loss'}>{g.right ? 'Right' : 'Wrong'}</span></span></div>)}
      </div>
      {guesses.length > 3 && <button type="button" className="link" aria-expanded={all} onClick={() => setAll(!all)}>{all ? 'Show less' : `Show all ${guesses.length}`}</button>}
    </section>
  );
}
