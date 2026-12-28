import { Link } from 'react-router';
import { Icon } from '../../components/Icon';
import { RowList, type RowItem } from '../../components/RowList';
import { Amt, BackHeader, BottomBar, useBack, useSave, Wait } from '../../components/ui';
import { api, refreshAll } from '../../lib/api';
import { useAccounts } from '../../lib/data';
import { indiaToday, sinceDay } from '../../lib/dates';
import { useInvestments, useSips, whole, type GoldNow } from '../../lib/invest';
import { rupees } from '../../lib/money';
import { inDays } from '../../lib/plan';
import { AddFdView } from './AddFdView';
import { InvestmentsView } from './InvestmentsView';

const KINDS = [
  ['/investments/add-fd', 'fixed-deposit', 'Fixed deposit', 'Bank, amount, rate and months'], ['/investments/add/sip', 'sip', 'Monthly SIP', 'A fund you buy every month'],
  ['/investments/add/fund', 'mutual-fund', 'Mutual fund', 'Units you bought one time'], ['/investments/add/stock', 'stocks', 'Stock', 'How many shares, and what you paid'],
  ['/investments/add/gold', 'gold', 'Gold', 'Grams, and what you paid'],
] as const;
const CALCULATOR: RowItem = { to: '/investments/sip-calculator', icon: 'calculator', name: 'SIP calculator', text: 'What a SIP can become' };

export function Investments() {
  const data = useInvestments();
  if (!data.data) return <div className="screen"><BackHeader title="Investments" /><Wait error={data.error} retry={() => data.refetch()} /><BottomBar current="/worth" /></div>;
  const question = data.data.priceQuestions[0];
  if (question) return <PriceQuestion {...question} />;
  if (!data.data.fixedDeposits.length && !data.data.holdings.length) {
    return (
      <div className="screen">
        <BackHeader title="Investments" />
        <div className="glass empty"><div className="label">Nothing here yet</div><p className="soft">{data.data.notPlacedPaise ? <>You sent <Amt>{(data.data.notPlacedPaise / 100).toLocaleString('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 0 })}</Amt> to investments. What did you buy?</> : 'Add what you own. I do the sums. Buying is not counted as spending.'}</p></div>
        <Kinds />
        <section><h2 className="title">Not sure yet?</h2><RowList rows={[CALCULATOR]} /></section>
        <BottomBar current="/worth" />
      </div>
    );
  }
  return <InvestmentsView data={data.data} today={indiaToday()}><GoldRows gold={data.data.gold ?? []} /><SipRows /></InvestmentsView>;
}

/** What one gram costs now, and how it moved on the last market day. */
function GoldRows({ gold }: { gold: GoldNow[] }) {
  if (!gold.length) return null;
  const text = ({ follows, day }: GoldNow) => {
    if (!follows) return "Type today's price once";
    if (!day) return 'The first change comes soon';
    const paise = whole(day.gramPaise);
    return paise === 0 ? `Same as ${sinceDay(day.from, indiaToday())}` : <>{paise > 0 ? 'Up' : 'Down'} {rupees(Math.abs(paise))} since {sinceDay(day.from, indiaToday())}</>;
  };
  return (
    <section>
      <h2 className="title">Gold price</h2>
      <RowList rows={gold.map((g) => ({ to: `/investments/${g.id}`, icon: 'gold', name: `1 gram, ${g.purity} carat`, text: text(g), paise: g.follows ? whole(g.gramPaise) : undefined }))} />
    </section>
  );
}

function SipRows() {
  const sips = useSips().data;
  const month = sips?.perMonthPaise ?? 0, next = sips?.items[0];
  return (
    <section>
      <h2 className="title">Every month</h2>
      <RowList rows={[
        { to: '/investments/sips', icon: 'sip', name: 'Monthly SIPs', text: next ? next.inDays <= 0 ? 'Did your SIP go through?' : `Next ${inDays(next.inDays)}` : 'Funds you buy every month', paise: month || undefined },
        { ...CALCULATOR, to: `${CALCULATOR.to}${month ? `?amount=${month / 100}` : ''}` },
      ]} />
    </section>
  );
}

/** replace: after saving, Back goes to Investments and not to this list again. */
function Kinds({ replace }: { replace?: boolean }) {
  return (
    <div className="glass list">
      {KINDS.map(([to, icon, name, text]) => (
        <Link key={to} to={to} replace={replace} className="pic-row"><Icon name={icon} /><span className="grow"><span className="block label">{name}</span><span className="block soft">{text}</span></span><Icon name="line-chevron" /></Link>
      ))}
    </div>
  );
}

export const ChooseKind = () => <div className="screen"><BackHeader title="Add an investment" /><Kinds replace /></div>;

function PriceQuestion({ id, name, before, now }: { id: number; name: string; before: number; now: number }) {
  const { busy, save } = useSave();
  const answer = (right: boolean) => save(() => api(`/prices/${id}/answer`, 'POST', { right }), 'Saved');
  return (
    <div className="screen">
      <BackHeader title="Is this price right?" />
      <div className="glass empty"><div className="label">{name}</div><p className="soft">It went from <Amt>₹{before.toLocaleString('en-IN')}</Amt> to <Amt>₹{now.toLocaleString('en-IN')}</Amt>. That is a big change for one day. It may be a split.</p></div>
      <div className="stack">
        <button type="button" className="wide" disabled={busy} onClick={() => answer(true)}>Yes, use it</button>
        <button type="button" className="chip" disabled={busy} onClick={() => answer(false)}>No, keep the old price</button>
      </div>
    </div>
  );
}

const ORDER = ['ICICI', 'SLICE', 'UNION'];
/** "Union Bank" is just "Union" on this screen, as in the design. */
const short = (name: string) => (ORDER.includes(name.replace(/ bank$/i, '').toUpperCase()) ? name.replace(/ bank$/i, '') : name);

export function AddFd() {
  const accounts = useAccounts();
  const back = useBack();
  const { busy, error, save } = useSave();
  if (!accounts.data) return <div className="screen"><BackHeader title="Add FD" /><Wait error={accounts.error} retry={() => accounts.refetch()} /></div>;
  const rank = (name: string) => { const i = ORDER.indexOf(short(name).toUpperCase()); return i < 0 ? 9 : i; };
  const banks = accounts.data.filter((a) => a.active && a.type === 'BANK').map((a) => ({ id: a.id, name: short(a.name) })).sort((a, b) => rank(a.name) - rank(b.name));
  let made: { id: number; addedBank: number | null };
  // Undo also hides the bank that came with it. Adding that bank again brings it back.
  const undo = async () => {
    await api(`/investments/${made.id}`, 'DELETE');
    if (made.addedBank) await api(`/accounts/${made.addedBank}`, 'PATCH', { active: false });
    await refreshAll();
  };
  return <AddFdView canAdd banks={banks} busy={busy} problem={error} start={{ bank: banks[0]?.id ?? null, amount: '', rate: '', months: '12', startDate: indiaToday(), remind: true }}
    onSave={(fd) => save(async () => { made = await api('/investments/fd', 'POST', fd); }, 'FD saved', { after: () => back('/investments'), undo })} />;
}
