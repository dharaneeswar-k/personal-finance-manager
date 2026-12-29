import type { ReactNode } from 'react';
import { Icon } from '../../components/Icon';
import { Amt } from '../../components/ui';
import { dayMonth } from '../../lib/dates';
import { rupees } from '../../lib/money';
import { GROUPS, groupOf, shares, type Group, type PayLine, type SplitPlan } from '../../lib/payday';

/** Where the salary goes, on the violet card. A group without money is left out. */
export function SplitBar({ amounts }: { amounts: Record<Group, number> }) {
  const shown = GROUPS.filter((g) => amounts[g.name] > 0);
  const percent = shares(shown.map((g) => amounts[g.name]));
  if (!shown.length) return null;
  return (
    <>
      <div className="own-bar" role="img" aria-label={shown.map((g, i) => `${g.name} ${percent[i]}%`).join(', ')}>{shown.map((g) => <div key={g.name} style={{ background: g.colour, flex: `${amounts[g.name]} 0 0` }} />)}</div>
      <div className="own-key four" aria-hidden="true">{shown.map((g, i) => <span key={g.name}><span style={{ background: g.colour }} />{g.name} {percent[i]}%</span>)}</div>
    </>
  );
}

export function groups(plan: SplitPlan): Record<Group, number> {
  const out: Record<Group, number> = { Must: plan.mustPaise + plan.gonePaise, Save: 0, Invest: plan.sipsPaise, Spend: plan.poolPaise };
  for (const p of plan.parts) out[groupOf(p.kind)] += p.amountPaise;
  return out;
}

const names = (lines: PayLine[]) => [...new Set(lines.map((l) => l.name))].join(', ');

export const Row = ({ icon, name, text, paise, bad }: { icon: string; name: string; text?: ReactNode; paise: number; bad?: boolean }) => (
  <div className="pic-row"><Icon name={icon} /><span className="grow"><span className="block label cut">{name}</span>{text && <span className="block soft cut">{text}</span>}</span><Amt className={`list-amount${bad ? ' loss' : ''}`}>{rupees(paise)}</Amt></div>
);

/** Every part of a plan, and the rest for each day. The rows add up to the salary. */
export function PlanRows({ plan: p }: { plan: SplitPlan }) {
  return (
    <div className="glass list mt">
      {p.gonePaise > 0 && <Row icon="cash" name="Already gone" text="Since the salary came" paise={p.gonePaise} />}
      <Row icon="bills" name="Must pay" text={p.must.length ? names(p.must) : `Nothing until ${dayMonth(p.until)}`} paise={p.mustPaise} />
      {p.sipsPaise > 0 && <Row icon="sip" name="Monthly SIPs" text={names(p.sips)} paise={p.sipsPaise} />}
      {p.parts.filter((x) => x.amountPaise > 0).map((x) => <Row key={x.kind + (x.ref ?? x.name)} icon={x.icon} name={x.name} paise={x.amountPaise}
        text={x.targetPaise === null ? (x.kind === 'INVEST' ? 'To invest' : 'To save') : <>Then <Amt>{rupees(x.savedPaise! + x.amountPaise)}</Amt> of <Amt>{rupees(x.targetPaise)}</Amt></>} />)}
      {p.tooMuchPaise > 0
        ? <Row icon="cash" name="Too much" text="More than the salary" paise={-p.tooMuchPaise} bad />
        : <Row icon="food" name="Daily spending" text={<><Amt>{rupees(p.aDayPaise)}</Amt> a day for {p.days} {p.days === 1 ? 'day' : 'days'}</>} paise={p.poolPaise} />}
    </div>
  );
}
