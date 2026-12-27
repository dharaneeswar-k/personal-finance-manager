import { useInfiniteQuery } from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { Amt, BottomBar, Wait } from '../components/ui';
import { api, type HistoryPage, type Txn } from '../lib/api';
import { useAccounts, useCategories } from '../lib/data';
import { addDays, dayName, indiaToday } from '../lib/dates';
import { listAmount, rupees } from '../lib/money';

function range(when: string, today: string): [string, string] | null {
  const first = `${today.slice(0, 7)}-01`;
  if (when === 'week') return [addDays(today, -6), today];
  if (when === 'month') return [first, today];
  if (when === 'last') { const end = addDays(first, -1); return [`${end.slice(0, 7)}-01`, end]; }
  return null;
}

export const detail = (t: Txn) =>
  [t.parts.length ? `Split in ${t.parts.length}` : t.category !== t.name ? t.category : null,
    t.type === 'REFUND' && t.name !== 'Refund' ? 'refund' : null,
    t.toAccount ? (t.type === 'TRANSFER_IN' ? `${t.toAccount} to ${t.account}` : `${t.account} to ${t.toAccount}`) : t.account].filter(Boolean).join(', ');

export function History() {
  const [params, setParams] = useSearchParams();
  const accounts = useAccounts();
  const categories = useCategories();
  const get = (name: string) => params.get(name) ?? '';
  const set = (name: string, value: string) => setParams((p) => { if (value) p.set(name, value); else p.delete(name); return p; }, { replace: true });
  const [typed, setTyped] = useState(get('q'));
  const today = indiaToday();

  useEffect(() => {
    const timer = setTimeout(() => { if (typed !== get('q')) set('q', typed); }, 300);
    return () => clearTimeout(timer);
  });

  const when = get('when');
  const dates = when === 'choose' ? [get('from'), get('to')] : range(when, today);
  const query = new URLSearchParams();
  for (const [name, value] of [['q', get('q')], ['accountId', get('account')], ['categoryId', get('category')], ['direction', get('direction')], ['from', dates?.[0]], ['to', dates?.[1]]]) {
    if (value) query.set(name!, value);
  }
  const search = query.toString();
  const list = useInfiniteQuery({
    queryKey: ['history', search],
    initialPageParam: '',
    queryFn: ({ pageParam }) => api<HistoryPage>(`/transactions?${search}${pageParam && `&before=${pageParam}`}`),
    getNextPageParam: (last) => last.next,
    placeholderData: (before) => before,
  });
  const days = list.data?.pages.flatMap((p) => p.days) ?? [];
  const filtered = search !== '';

  return (
    <div className="screen">
      <h1 className="title">History</h1>
      <div className="stack">
        <label className="glass box line"><span className="sr">Search</span>
          <input type="search" style={{ flex: 1, textAlign: 'left', fontWeight: 500 }} placeholder="Shop, amount or note" value={typed} onChange={(e) => setTyped(e.target.value)} />
        </label>
        <div className="chips scroll">
          <select aria-label="Account" className={`chip small${get('account') ? ' on' : ''}`} value={get('account')} onChange={(e) => set('account', e.target.value)}>
            <option value="">All accounts</option>{accounts.data?.map((a) => <option key={a.id} value={a.id}>{a.name}</option>)}
          </select>
          <select aria-label="Category" className={`chip small${get('category') ? ' on' : ''}`} value={get('category')} onChange={(e) => set('category', e.target.value)}>
            <option value="">All categories</option>{categories.data?.map((c) => <option key={c.id} value={c.id}>{c.name}{c.kind === 'INCOME' ? ' (money in)' : ''}</option>)}
          </select>
          <select aria-label="Dates" className={`chip small${when ? ' on' : ''}`} value={when} onChange={(e) => set('when', e.target.value)}>
            <option value="">Any date</option><option value="week">Last 7 days</option><option value="month">This month</option><option value="last">Last month</option><option value="choose">Choose dates</option>
          </select>
          <select aria-label="Money in or out" className={`chip small${get('direction') ? ' on' : ''}`} value={get('direction')} onChange={(e) => set('direction', e.target.value)}>
            <option value="">In and out</option><option value="in">Money in</option><option value="out">Money out</option>
          </select>
        </div>
        {when === 'choose' && <>
          <label className="glass box line"><span className="soft">From</span><input type="date" max={today} value={get('from')} onChange={(e) => set('from', e.target.value)} /></label>
          <label className="glass box line"><span className="soft">To</span><input type="date" max={today} value={get('to')} onChange={(e) => set('to', e.target.value)} /></label>
        </>}
      </div>

      {!list.data ? <Wait error={list.error} retry={() => list.refetch()} /> : days.length === 0 ? (
        <div className="glass empty">
          <div className="label">{filtered ? 'Nothing matches' : 'Nothing here yet'}</div>
          <p className="soft">{filtered ? 'Try another word, or clear the filters.' : 'Tap + to add your first expense.'}</p>
          {filtered && <button type="button" className="link" onClick={() => { setTyped(''); setParams({}, { replace: true }); }}>Clear filters</button>}
        </div>
      ) : days.map((d) => (
        <section key={d.date} aria-label={dayName(d.date, today)}>
          <div className="row"><h2 className="label">{dayName(d.date, today)}</h2>{d.spentPaise !== 0 && <span className="soft"><Amt>{rupees(Math.abs(d.spentPaise))}</Amt> {d.spentPaise > 0 ? 'spent' : 'came back'}</span>}</div>
          <div className="glass list" style={{ marginTop: 10 }}>
            {d.items.map((t) => (
              <Link key={t.id} to={`/entry/${t.id}`}>
                <div className="cut"><div className="label cut">{t.name}</div><div className="soft cut">{detail(t)}</div></div>
                <Amt block className={`list-amount${t.amountPaise > 0 && t.type !== 'TRANSFER_IN' ? ' in' : ''}`}>{listAmount(t.amountPaise)}</Amt>
              </Link>
            ))}
          </div>
        </section>
      ))}
      {list.hasNextPage && <button type="button" className="chip" disabled={list.isFetchingNextPage} onClick={() => list.fetchNextPage()}>Show older</button>}
      <BottomBar current="History" />
    </div>
  );
}
