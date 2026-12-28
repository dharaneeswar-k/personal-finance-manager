import { WorthLine } from '../../components/WorthLine';
import { Amt } from '../../components/ui';
import { addDays, dayName, dayShort, fullDay, indiaToday, sinceDay } from '../../lib/dates';
import { whole, type Gold, type GoldMove } from '../../lib/invest';
import { rupees, signed } from '../../lib/money';

const percent = (n: number) => `${Math.abs(n).toLocaleString('en-IN', { maximumFractionDigits: 2 })}%`;
const way = (n: number) => (n < 0 ? 'Down' : 'Up');

/** How his gold moved, as one gram and as all he has, and the sum behind the price. */
export function GoldPrice({ gold: g, gramPaise }: { gold: Gold; gramPaise: number }) {
  const today = indiaToday();
  if (!g.follows) return <div className="glass empty"><div className="label">Type today's shop price once</div><p className="soft">I only know the price of {fullDay(g.typedOn)}. After you type today's price for 1 gram, it goes up and down by itself every night.</p></div>;
  const name = (m: GoldMove) => ({ DAY: `Since ${sinceDay(m.from, today)}`, WEEK: 'In a week', MONTH: 'In a month' }[m.span]);
  return (
    <section>
      <h2 className="title">Gold price</h2>
      {g.moves.length > 0 && <div className="glass list mt">
        {g.moves.map((m) => (
          <div key={m.span}>
            <div><div className="label">{name(m)}</div><div className="soft">{m.percent === 0 ? 'The same' : `${way(m.percent)} ${percent(m.percent)}, ${rupees(whole(Math.abs(m.gramPaise)))} a gram`}</div></div>
            <Amt className={`list-amount ${m.worthPaise < 0 ? 'loss' : 'in'}`}>{signed(whole(m.worthPaise))}</Amt>
          </div>
        ))}
      </div>}
      {g.line.length > 1 && <div className="glass thing mt"><WorthLine line={g.line} label="Price of 1 gram" end={g.day === today ? 'Today' : dayShort(g.day)} day={(d) => (d === today ? '1 gram today' : `1 gram, ${dayName(d, today)}`)} /></div>}
      <p className="note">{g.percent === null
        ? <>You typed {rupees(Math.round(g.typed * 100))} for 1 gram. The first change comes after the next market day.</>
        : <>You typed {rupees(Math.round(g.typed * 100))} {g.typedOn === today ? 'today' : g.typedOn === addDays(today, -1) ? 'yesterday' : `on ${dayName(g.typedOn, today)}`}. Since then gold funds went {way(g.percent).toLowerCase()} {percent(g.percent)} (the middle of {g.funds} funds). So 1 gram is {rupees(whole(gramPaise))}.</>}</p>
      <p className="note">Once a day, after the market closes. A shop's price can be a little different, and making charges are not counted.{g.typeAgain && ' You typed it more than 3 months ago. Type the shop price again to keep it right.'}</p>
    </section>
  );
}
