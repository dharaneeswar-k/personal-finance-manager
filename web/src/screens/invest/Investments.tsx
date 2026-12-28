import { Link, useNavigate } from 'react-router';
import { Icon } from '../../components/Icon';
import { Amt, BackHeader, BottomBar, useBack, useSave, Wait } from '../../components/ui';
import { api, refreshAll } from '../../lib/api';
import { useAccounts } from '../../lib/data';
import { indiaToday } from '../../lib/dates';
import { useInvestments } from '../../lib/invest';
import { AddFdView } from './AddFdView';
import { InvestmentsView } from './InvestmentsView';

const KINDS = [
  ['/investments/add-fd', 'fixed-deposit', 'Fixed deposit', 'Bank, amount, rate and months'], ['/investments/add/stock', 'stocks', 'Stock', 'How many shares, and what you paid'],
  ['/investments/add/fund', 'mutual-fund', 'Mutual fund', 'One time, or a monthly SIP'], ['/investments/add/gold', 'gold', 'Gold', 'Grams, and what you paid'],
] as const;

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
        <BottomBar current="/worth" />
      </div>
    );
  }
  return <InvestmentsView data={data.data} today={indiaToday()} />;
}

function Kinds() {
  return (
    <div className="glass list">
      {KINDS.map(([to, icon, name, text]) => (
        <Link key={to} to={to} className="pic-row"><Icon name={icon} /><span className="grow"><span className="block label">{name}</span><span className="block soft">{text}</span></span><Icon name="line-chevron" /></Link>
      ))}
    </div>
  );
}

export const ChooseKind = () => <div className="screen"><BackHeader title="Add an investment" /><Kinds /></div>;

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
const short = (name: string) => name.replace(/ bank$/i, '');

export function AddFd() {
  const accounts = useAccounts();
  const navigate = useNavigate();
  const back = useBack();
  const { busy, error, save } = useSave();
  if (!accounts.data) return <div className="screen"><BackHeader title="Add FD" /><Wait error={accounts.error} retry={() => accounts.refetch()} /></div>;
  const rank = (name: string) => { const i = ORDER.indexOf(short(name).toUpperCase()); return i < 0 ? 9 : i; };
  const banks = accounts.data.filter((a) => a.active && a.type === 'BANK').map((a) => ({ id: a.id, name: short(a.name) })).sort((a, b) => rank(a.name) - rank(b.name));
  if (!banks.length) return <div className="screen"><BackHeader title="Add FD" /><div className="glass empty"><div className="label">Add a bank account first</div><button type="button" className="link" onClick={() => navigate('/settings')}>Go to Settings</button></div></div>;
  let id = 0;
  return <AddFdView banks={banks} busy={busy} problem={error} start={{ bank: banks[0]!.id, amount: '', rate: '', months: '12', startDate: indiaToday(), remind: true }}
    onSave={(fd) => save(async () => { id = (await api<{ id: number }>('/investments/fd', 'POST', fd)).id; }, 'FD saved', { after: () => back('/investments'), undo: () => api(`/investments/${id}`, 'DELETE').then(() => refreshAll()) })} />;
}
