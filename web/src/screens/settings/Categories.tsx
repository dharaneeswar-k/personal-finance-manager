import { useState } from 'react';
import { BackHeader, Box, Switch, Wait } from '../../components/ui';
import type { Category } from '../../lib/api';
import { useCategories } from '../../lib/data';
import { POT } from '../../lib/pot';
import { Part, useQuickSave, type Save } from './pieces';

export function Categories() {
  const categories = useCategories();
  const save = useQuickSave();
  if (!categories.data) return <div className="screen"><BackHeader title="Categories" /><Wait error={categories.error} retry={() => categories.refetch()} /></div>;
  return (
    <div className="screen">
      <BackHeader title="Categories" />
      <Part title="Spending">
        <p className="soft">Tap one to change it. "Daily" means it counts in your daily limit.</p>
        <CategoryList kind="EXPENSE" items={categories.data} save={save} />
      </Part>
      <Part title="Income"><CategoryList kind="INCOME" items={categories.data} save={save} /></Part>
    </div>
  );
}

function CategoryList({ kind, items, save }: { kind: Category['kind']; items: Category[]; save: Save }) {
  const [adding, setAdding] = useState<string | null>(null);
  return <>
    <div className="glass list">{items.filter((c) => c.kind === kind).map((c) => <CategoryRow key={c.id} category={c} save={save} />)}</div>
    {adding === null ? <button type="button" className="link" onClick={() => setAdding('')}>{kind === 'EXPENSE' ? 'Add a category' : 'Add an income source'}</button> : <>
      <Box label="Name" value={adding} onChange={setAdding} maxLength={30} />
      <button type="button" className="wide" disabled={!adding.trim()} onClick={async () => { if (await save('/categories', 'POST', { name: adding, kind }, 'Added')) setAdding(null); }}>Add</button>
    </>}
  </>;
}

function CategoryRow({ category: c, save }: { category: Category; save: Save }) {
  const [open, setOpen] = useState(false);
  const [name, setName] = useState(c.name);
  const change = (body: object, done: string) => save(`/categories/${c.id}`, 'PATCH', body, done);
  if (!open) {
    return <button type="button" onClick={() => setOpen(true)}><span className="label cut">{c.name}</span><span className="soft">{!c.active ? 'Removed' : c.kind === 'EXPENSE' && c.countsInDailyLimit ? 'Daily' : ''}</span></button>;
  }
  return (
    <div style={{ display: 'grid' }}>
      <div className="row"><span className="label cut">{c.name}</span><button type="button" className="link" onClick={() => setOpen(false)}>Close</button></div>
      <Box label="Name" value={name} onChange={setName} maxLength={30} />
      {name.trim() && name !== c.name && <button type="button" className="link" onClick={() => change({ name }, 'Name saved')}>Save name</button>}
      {c.kind === 'EXPENSE' && <Switch on={c.countsInDailyLimit} title="Counts in my daily limit" detail={`Changes your ${POT} for old days too`} onChange={(on) => change({ countsInDailyLimit: on }, 'Saved')} />}
      <button type="button" className={`link${c.active ? ' danger' : ''}`} onClick={() => change({ active: !c.active }, c.active ? 'Removed. Old entries keep it.' : 'It is back')}>{c.active ? 'Remove' : 'Use it again'}</button>
    </div>
  );
}
