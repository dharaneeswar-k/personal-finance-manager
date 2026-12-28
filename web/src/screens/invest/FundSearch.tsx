import { useQuery } from '@tanstack/react-query';
import { useDeferredValue } from 'react';
import { Amt, Box } from '../../components/ui';
import { api } from '../../lib/api';
import type { Scheme } from '../../lib/invest';

/** The fund by its name, from the official list. A name that is not in the list is fine too. */
export function FundSearch({ name, chosen, onName, onChoose }: { name: string; chosen: Scheme | null; onName: (v: string) => void; onChoose: (s: Scheme) => void }) {
  const text = useDeferredValue(name.trim());
  const found = useQuery({ queryKey: ['funds', text], enabled: text.length >= 3 && !chosen, queryFn: () => api<Scheme[]>(`/funds/search?q=${encodeURIComponent(text)}`) });
  return (
    <section className="stack">
      <Box label="Fund" value={name} onChange={onName} maxLength={200} placeholder="Search by name" />
      {chosen ? <p className="soft">Price for one unit: <Amt>₹{chosen.nav}</Amt>. It updates by itself every night.</p>
        : found.data?.length ? <div role="group" aria-label="Funds found" className="glass list found">
          {found.data.map((s) => <button key={s.code} type="button" onClick={() => onChoose(s)}><span className="label">{s.name}</span></button>)}
        </div>
          : found.data ? <p className="soft">Not in the list yet. You can keep this name and type its price yourself.</p>
            : <p className="soft">Direct and Regular, and Growth and IDCW, are different funds. Choose the full name on your statement.</p>}
    </section>
  );
}
