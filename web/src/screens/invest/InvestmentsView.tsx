import type { ReactNode } from 'react';
import { Link } from 'react-router';
import { Icon } from '../../components/Icon';
import { Amt, BottomBar } from '../../components/ui';
import { dayMonth, fullDay, longDay } from '../../lib/dates';
import { whole, type HoldingType, type Investments } from '../../lib/invest';
import { rupees, signed } from '../../lib/money';
import { inDays } from '../../lib/plan';

const KEY: Record<HoldingType, [string, string]> = { FD: ['FD', '#FFFFFF'], STOCK: ['Stocks', '#B9A6FF'], FUND: ['Funds', '#7FD6FF'], GOLD: ['Gold', '#FFD166'] };
const show = (paise: number) => rupees(whole(paise));
const Gain = ({ paise }: { paise: number }) => <Amt className={`strong ${paise < 0 ? 'loss' : 'in'}`}>{signed(whole(paise))}</Amt>;
const when = (day: string, today: string) => (day.slice(0, 4) === today.slice(0, 4) || inYear(day, today) ? dayMonth(day) : fullDay(day));
/** Within the next 60 days the year is clear. */
const inYear = (day: string, today: string) => Date.parse(day) - Date.parse(today) < 60 * 86400_000;

/** The approved Investments screen. Every value comes from ui-reference/investments.html. children: newer than the picture, his SIPs. */
export function InvestmentsView({ data: d, today, children }: { data: Investments; today: string; children?: ReactNode }) {
  const to = (type: HoldingType) => (d.groups.find((g) => g.type === type)?.putInPaise ? `#${type === 'FD' ? 'deposits' : 'holdings'}` : type === 'FD' ? '/investments/add-fd' : `/investments/add/${type.toLowerCase()}`);
  return (
    <div className="screen">
      <header className="back-head">
        <Link className="glass round" to="/worth" aria-label="Back"><Icon name="line-back" /></Link>
        <h1 className="title">Investments</h1>
        <Link className="glass round" to="/investments/add" aria-label="Add an investment"><Icon name="line-add" size={24} /></Link>
      </header>

      <section className="card">
        <h2 className="card-label">Worth today</h2>
        <Amt block className={`big ${show(d.worthPaise).length > 10 ? 'long' : 'mid'}`}>{show(d.worthPaise)}</Amt>
        <div className="card-line own-line"><span>You put in <Amt>{show(d.putInPaise)}</Amt></span><span>{d.profitPaise < 0 ? 'Loss' : 'Profit'} <Amt>{signed(whole(d.profitPaise))}</Amt></span></div>
        <div aria-hidden="true" className="own-bar">{d.groups.map((g) => <div key={g.type} style={{ flex: g.valuePaise, background: KEY[g.type][1] }} hidden={!g.valuePaise} />)}</div>
        <div className="own-key">{d.groups.map((g) => <span key={g.type}><span style={{ background: KEY[g.type][1] }} />{KEY[g.type][0]} {g.percent}%</span>)}</div>
      </section>

      {d.notPlacedPaise > 0 && (
        <Link to="/investments/add" className="glass check">
          <span className="grow"><span className="block label">What did you buy?</span><span className="block soft">You sent <Amt>{rupees(d.notPlacedPaise)}</Amt> to investments</span></span><Icon name="line-chevron" />
        </Link>
      )}

      <section>
        <h2 className="title">What you own</h2>
        <div className="own-tiles">
          {d.groups.map((g) => {
            const body = <>
              <Icon name={g.icon} />
              <span className="tile-name">{g.label}</span>
              <Amt className="own-value">{show(g.valuePaise)}</Amt>
              <span className="own-gain">{g.putInPaise ? <Gain paise={g.valuePaise - g.putInPaise} /> : <span className="link-text">Add</span>}</span>
            </>;
            const target = to(g.type);
            return target.startsWith('#')
              ? <button key={g.type} type="button" className="glass own-tile" onClick={() => document.getElementById(target.slice(1))?.scrollIntoView({ behavior: 'smooth' })}>{body}</button>
              : <Link key={g.type} className="glass own-tile" to={target}>{body}</Link>;
          })}
        </div>
      </section>

      {children}

      {d.comingUp.length > 0 && <section>
        <h2 className="title">Coming up</h2>
        <div className="glass list mt">
          {d.comingUp.map((n) => (
            <Link key={`${n.id}${n.name}`} to={d.fixedDeposits.some((f) => f.id === n.id) ? `/investments/fd/${n.id}` : `/investments/${n.id}`}>
              <div className="cut"><div className="label cut">{n.name}</div><div className="soft">{when(n.date, today)}</div></div>
              <div className="list-end"><Amt block className="list-amount">{show(n.amountPaise)}</Amt><div className="soft">{inDays(n.inDays)}</div></div>
            </Link>
          ))}
        </div>
      </section>}

      {d.fixedDeposits.length > 0 && <section id="deposits">
        <h2 className="title">Fixed deposits</h2>
        <div className="stack mt">
          {d.fixedDeposits.map((f) => (
            <Link key={f.id} to={`/investments/fd/${f.id}`} className="glass thing">
              <span className="between label"><span>{f.name}</span><Amt>{show(f.valuePaise)}</Amt></span>
              <span className="between soft"><span><Amt>{show(f.amountPaise)}</Amt> at {f.rate}%</span><Gain paise={f.valuePaise - f.amountPaise} /></span>
              <span className="thing-bar"><span style={{ width: `${f.barPercent}%`, background: '#2467D6' }} /></span>
              <span className="between soft under"><span>{fullDay(f.startDate)}</span><span>{fullDay(f.maturityDate)}</span></span>
            </Link>
          ))}
        </div>
      </section>}

      {d.holdings.length > 0 && <section id="holdings">
        <h2 className="title">Stocks, funds and gold</h2>
        <div className="glass list mt">
          {d.holdings.map((h) => (
            <Link key={h.id} to={`/investments/${h.id}`}>
              <div className="cut"><div className="label cut">{h.name}</div><div className="soft">{h.detail}</div></div>
              <div className="list-end"><Amt block className="list-amount">{show(h.valuePaise)}</Amt><div className="soft"><Gain paise={h.valuePaise - h.putInPaise} /></div></div>
            </Link>
          ))}
        </div>
        {d.pricesFrom && <p className="note">Prices from {longDay(d.pricesFrom)}</p>}
      </section>}

      <BottomBar current="/worth" />
    </div>
  );
}
