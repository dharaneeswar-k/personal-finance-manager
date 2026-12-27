import { Link } from 'react-router';
import { Icon } from '../components/Icon';
import { Amt, BottomBar, useHide } from '../components/ui';
import type { HomeData } from '../lib/api';
import { longDay } from '../lib/dates';
import { listAmount, rupees, signed } from '../lib/money';
import { POT } from '../lib/pot';

const size = (text: string) => (text.length <= 6 ? 'big' : text.length <= 8 ? 'big mid' : 'big long');

/** The approved Home screen. Every value comes from ui-reference/home.html. */
export function HomeView({ home, freshCoin }: { home: HomeData; freshCoin?: boolean }) {
  const { hidden, toggle } = useHide();
  const { today, month, undiyal: pot, budgets, accounts, recent } = home;
  const spentToday = Math.max(0, today.spentPaise);
  const over = today.overPaise > 0;
  const headline = !today.limitSet ? spentToday : over ? today.overPaise : today.leftPaise;
  const percent = today.limitPaise > 0 ? Math.min(100, Math.round((spentToday / today.limitPaise) * 100)) : over ? 100 : 0;
  const monthParts = [['Money in', month.incomePaise], ['Spent', month.spentPaise], ['Saved', month.savedPaise]] as const;
  const longMonth = monthParts.some(([, p]) => rupees(p).length > 8);

  return (
    <div className="screen">
      <header className="head">
        <Link to="/settings" className="grow">
          <div className="title cut">Hi, {home.name}</div>
          <div className="date">{longDay(home.date)}</div>
        </Link>
        <div className="head-buttons">
          <button type="button" className="glass round" aria-label="Hide amounts" aria-pressed={hidden} onClick={toggle}><Icon name={hidden ? 'line-eye-off' : 'line-eye'} /></button>
          <Link to="/notifications" className="glass round" aria-label="Notifications"><Icon name="line-bell" /></Link>
        </div>
      </header>

      <section className="card">
        <h1 className="card-label">{!today.limitSet ? 'Spent today' : over ? 'Today' : 'Left to spend today'}</h1>
        <Amt block className={size(rupees(headline))}>{rupees(headline)}</Amt>
        {over && today.limitSet && <div className="card-value">over today</div>}
        {today.limitSet ? <>
          <div className="card-bar" role="img" aria-label={hidden ? 'Spending today, amounts hidden' : `${rupees(spentToday)} of today's ${rupees(today.limitPaise)} spent`}><div style={{ width: `${percent}%` }} /></div>
          <div className="card-line"><span><Amt>{rupees(spentToday)}</Amt> spent</span><span>Daily limit <Amt>{rupees(today.limitPaise)}</Amt></span></div>
        </> : <Link to="/settings" className="card-link">Set your daily limit</Link>}
        <h2 className="card-label card-part">This month</h2>
        <div className={`card-three${longMonth ? ' tight' : ''}`}>
          {monthParts.map(([label, paise]) => <div key={label}><div className="card-small">{label}</div><Amt block className="card-value">{rupees(paise)}</Amt></div>)}
        </div>
      </section>

      <Link to="/undiyal" className={`glass pot${freshCoin ? ' fresh' : ''}`}>
        <Icon name="undiyal" />
        <span className="grow">
          <span className="pot-name">{POT}</span>
          <span className="block soft">
            {!pot.started ? 'Starts with your daily limit'
              : pot.yesterdayPaise === null ? 'Goes in at midnight'
              : <><Amt className={`strong ${pot.yesterdayPaise > 0 ? 'in' : ''}`}>{signed(pot.yesterdayPaise)}</Amt> yesterday</>}
          </span>
        </span>
        <Amt className="pot-total">{rupees(pot.totalPaise)}</Amt>
      </Link>

      {home.toCheckCount > 0 && (
        <Link to="/history" className="glass check">
          <span className="badge">{home.toCheckCount}</span>
          <span className="grow"><span className="block label">Payments to check</span><span className="block soft">Tell me what these were for</span></span>
          <Icon name="line-chevron" />
        </Link>
      )}

      <section>
        <h2 className="title">Budgets</h2>
        <div className="tiles">
          {budgets.map((b) => (
            <Link key={b.categoryId} to={`/history?category=${b.categoryId}`} className="glass tile">
              <Icon name={b.icon} />
              <span className="tile-name">{b.category}</span>
              <Amt className="block soft">{b.leftPaise < 0 ? `${rupees(-b.leftPaise)} over` : `${rupees(b.leftPaise)} left`}</Amt>
              <span className="tile-bar"><span style={{ width: `${b.barPercent}%`, background: b.colour }} /></span>
            </Link>
          ))}
          <Link to="/plan" className="add-tile"><Icon name="line-add" />Add budget</Link>
        </div>
      </section>

      <section>
        <div className="row" style={{ alignItems: 'baseline' }}><h2 className="title">Accounts</h2><Amt className="account-total">{rupees(accounts.totalPaise)}</Amt></div>
        <div className="accounts">
          {accounts.items.map((a) => (
            <Link key={a.id} to={`/history?account=${a.id}`} className="glass account">
              <div className="account-name cut">{a.name}</div>
              <Amt block className={`account-balance${rupees(a.balancePaise).length > 10 ? ' long' : ''}`}>{rupees(a.balancePaise)}</Amt>
            </Link>
          ))}
        </div>
      </section>

      <section>
        <h2 className="title">Recent</h2>
        {recent.length ? (
          <div className="glass list mt">
            {recent.map((t) => (
              <Link key={t.id} to={`/entry/${t.id}`}>
                <div className="cut"><div className="label cut">{t.name}</div><div className="soft">{t.when}, {t.account}</div></div>
                <Amt block className={`list-amount${t.amountPaise > 0 ? ' in' : ''}`}>{listAmount(t.amountPaise)}</Amt>
              </Link>
            ))}
          </div>
        ) : <div className="glass empty mt"><div className="label">Nothing here yet</div><p className="soft">Tap + to add your first expense.</p></div>}
      </section>

      <BottomBar current="Home" />
    </div>
  );
}
