import home from '../../../reference-data/home.json';
import type { HomeData } from '../lib/api';
import { HomeView } from './HomeView';

const COLOURS: Record<string, string> = {
  food: '#CF4328', travel: '#C98306', shopping: '#6A44D6', bills: '#2467D6', fun: '#C9357F', health: '#178A54', gym: '#3D5A99', family: '#0B7F7A',
};

/** Development only: the screens with the sample numbers, for ui-reference/compare.mjs. Left out of the real build. */
export function ReferenceHome() {
  const data = {
    ...home,
    today: { ...home.today, limitSet: true },
    undiyal: { ...home.undiyal, started: true },
    budgets: home.budgets.map((b, i) => ({ ...b, categoryId: i, colour: COLOURS[b.icon]! })),
    accounts: { ...home.accounts, items: home.accounts.items.map((a, id) => ({ ...a, id })) },
    recent: home.recent.map((r, id) => ({ ...r, id })),
  } satisfies HomeData;
  return <HomeView home={data} />;
}
