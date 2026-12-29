import { useQuery } from '@tanstack/react-query';
import { Amt, BackHeader, Wait } from '../../components/ui';
import { api, type Favourite } from '../../lib/api';
import { rupees } from '../../lib/money';
import { useQuickSave } from './pieces';

export const useFavourites = () => useQuery({ queryKey: ['favourites'], queryFn: () => api<Favourite[]>('/favourites') });

export function Favourites() {
  const favourites = useFavourites();
  const save = useQuickSave();
  if (!favourites.data) return <div className="screen"><BackHeader title="Favourites" /><Wait error={favourites.error} retry={() => favourites.refetch()} /></div>;
  return (
    <div className="screen">
      <BackHeader title="Favourites" />
      {favourites.data.length > 0 ? <section className="stack">
        <p className="soft">One tap in the + screen adds these.</p>
        <div className="glass list">{favourites.data.map((f) => (
          <div key={f.id}><span className="label cut">{f.name} <Amt>{rupees(f.amountPaise)}</Amt></span><button type="button" className="link danger" aria-label={`Remove ${f.name}`} onClick={() => save(`/favourites/${f.id}`, 'DELETE', undefined, 'Favourite removed')}>Remove</button></div>
        ))}</div>
      </section> : <div className="glass empty"><div className="label">No favourite yet</div><p className="soft">Open an entry you add often and save it as a favourite. Then one tap adds it.</p></div>}
    </div>
  );
}
