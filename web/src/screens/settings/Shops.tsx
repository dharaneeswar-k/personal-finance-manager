import { useQuery } from '@tanstack/react-query';
import { BackHeader, Wait } from '../../components/ui';
import { api, type Rule } from '../../lib/api';
import { useLearning } from '../../lib/report';
import { Part, useQuickSave } from './pieces';

export const useRules = () => useQuery({ queryKey: ['rules'], queryFn: () => api<Rule[]>('/rules') });

export function Shops() {
  const rules = useRules();
  const save = useQuickSave();
  if (!rules.data) return <div className="screen"><BackHeader title="Shops I know" /><Wait error={rules.error} retry={() => rules.refetch()} /></div>;
  return (
    <div className="screen">
      <BackHeader title="Shops I know" />
      {rules.data.length > 0 ? <section className="stack">
        <p className="soft">Payments to these are sorted by themselves.</p>
        <div className="glass list">{rules.data.map((r) => (
          <div key={r.id}><span className="cut"><span className="block label cut">{r.shop}</span><span className="block soft">{r.category}</span></span><button type="button" className="link danger" aria-label={`Forget ${r.shop}`} onClick={() => save(`/rules/${r.id}`, 'DELETE', undefined, 'I will ask again next time')}>Forget</button></div>
        ))}</div>
      </section> : <div className="glass empty"><div className="label">No shop yet</div><p className="soft">When you sort a payment, I remember the shop. The next payment there is sorted by itself.</p></div>}
      <Learning />
    </div>
  );
}

/** Says how much is missing before the model may guess. It never looks smart before it is measured. */
function Learning() {
  const { data: l } = useLearning();
  if (!l) return null;
  const missing = Math.max(0, l.needed - l.checked);
  return (
    <Part title="Learning your shops">
      <div className="glass thing">
        <span className="between label"><span>{l.on ? 'On' : 'Off for now'}</span><span>{Math.min(l.checked, l.needed)} of {l.needed}</span></span>
        <span className="thing-bar"><span style={{ width: `${Math.min(100, (l.checked / l.needed) * 100)}%`, background: '#6A44D6' }} /></span>
        <p className="soft under">{l.on ? 'It sorts shops I have no rule for, when it is sure.'
          : missing ? `It needs ${missing} more payments that you sorted. Until then I use simple rules and ask you.`
            : l.fullCategories < l.neededCategories ? `It needs ${l.neededEach} payments each in ${l.neededCategories} categories. You have ${l.fullCategories}.`
              : 'There is enough to learn from. The README shows the one command that trains it.'}</p>
      </div>
    </Part>
  );
}
