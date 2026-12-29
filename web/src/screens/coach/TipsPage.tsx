import { BackHeader, Wait } from '../../components/ui';
import { useCoach, type Tip } from '../../lib/coach';
import { TipCard } from './pieces';

/** Everything the coach would tell him now. */
export function TipsPage() {
  const tips = useCoach<Tip[]>('tips');
  return (
    <div className="screen">
      <BackHeader title="All my tips" />
      {!tips.data ? <Wait error={tips.error} retry={() => tips.refetch()} />
        : tips.data.length ? <><div className="glass list tips">{tips.data.map((t) => <TipCard key={t.key} tip={t} />)}</div><p className="note">The first ones bring you the most. If you hide a kind of tip often, it comes later the next time.</p></>
        : <div className="glass empty"><div className="label">Nothing to do now</div><p className="soft">I look again after every new payment.</p></div>}
    </div>
  );
}
