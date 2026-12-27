import home from '../../../reference-data/home.json';
import investments from '../../../reference-data/investments.json';
import type { HomeData } from '../lib/api';
import type { Investments } from '../lib/invest';
import { HomeView } from './HomeView';
import { AddFdView } from './invest/AddFdView';
import { InvestmentsView } from './invest/InvestmentsView';

const COLOURS: Record<string, string> = {
  food: '#CF4328', travel: '#C98306', shopping: '#6A44D6', bills: '#2467D6', fun: '#C9357F', health: '#178A54', gym: '#3D5A99', family: '#0B7F7A',
};

/* Development only: the screens with the sample numbers, for ui-reference/compare.mjs. Left out of the real build. */
function ReferenceHome() {
  const data = {
    ...home,
    unread: 0,
    today: { ...home.today, limitSet: true },
    undiyal: { ...home.undiyal, started: true },
    budgets: home.budgets.map((b, i) => ({ ...b, hasLimit: true, categoryId: i, colour: COLOURS[b.icon]! })),
    accounts: { ...home.accounts, items: home.accounts.items.map((a, id) => ({ ...a, id })) },
    recent: home.recent.map((r, id) => ({ ...r, id })),
  } satisfies HomeData;
  return <HomeView home={data} />;
}

function ReferenceInvestments() {
  const data = {
    ...investments,
    notPlacedPaise: 0,
    priceQuestions: [],
    comingUp: investments.comingUp.map((c, id) => ({ ...c, id })),
    fixedDeposits: investments.fixedDeposits.map((f) => ({ ...f, id: 1, accountId: 0, bankMaturityPaise: null, interestPaidOut: false, remind: true, matured: false })),
    holdings: investments.holdings.map((h, id) => ({ ...h, id, type: 'STOCK' })),
  } as Investments;
  return <InvestmentsView data={data} today="2026-12-27" />;
}

function ReferenceAddFd() {
  const fd = investments.addFdExample;
  return (
    <AddFdView banks={['ICICI', 'slice', 'Union'].map((name, id) => ({ id, name }))} onSave={() => {}}
      start={{ bank: 0, amount: (fd.amountPaise / 100).toLocaleString('en-IN'), rate: String(fd.rate), months: String(fd.months), startDate: fd.startDate, remind: fd.remind }} />
  );
}

const SCREENS = { home: ReferenceHome, investments: ReferenceInvestments, 'add-fd': ReferenceAddFd };
export function Reference({ screen }: { screen: string }) {
  const Screen = SCREENS[screen as keyof typeof SCREENS];
  return Screen ? <Screen /> : null;
}
