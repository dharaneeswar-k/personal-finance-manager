import { useState, type ReactNode } from 'react';
import { Link, useNavigate } from 'react-router';
import { Icon } from '../../components/Icon';
import { Amt, Problem, useSave } from '../../components/ui';
import { api } from '../../lib/api';
import { amounts, answerTip, startChallenge, undoTip, type Go, type Line, type State, type Tip } from '../../lib/coach';
import { rupees } from '../../lib/money';

/** A text of the coach. Every amount in it can be hidden, like everywhere. */
export const Say = ({ children }: { children: string }) => <>{amounts(children).map((part, i) => (i % 2 ? <Amt key={i}>{part}</Amt> : part))}</>;

/** Every line of a sum: its name, and an amount or a few words. */
export const Sum = ({ lines }: { lines: Line[] }) => (
  <div className="sum">
    {lines.map((l) => <div key={l.name} className="row"><span className="soft"><Say>{l.name}</Say></span>{l.paise !== null ? <Amt className="strong">{rupees(l.paise)}</Amt> : <span className="strong centre-end"><Say>{l.text ?? ''}</Say></span>}</div>)}
  </div>
);

/** One thing that opens: what he sees first, and the sum behind it. */
export function Fold({ icon, title, text, end, start = false, children }: { icon?: string; title: ReactNode; text?: ReactNode; end?: ReactNode; start?: boolean; children: ReactNode }) {
  const [open, setOpen] = useState(start);
  return (
    <div className="fold">
      <button type="button" className="pic-row" aria-expanded={open} onClick={() => setOpen(!open)}>
        {icon && <Icon name={icon} />}
        <span className="grow"><span className="block label">{title}</span>{text && <span className="block soft">{text}</span>}</span>
        {end}
        <span className={`turn${open ? ' up' : ''}`}><Icon name="line-chevron" /></span>
      </button>
      {open && <div className="fold-in">{children}</div>}
    </div>
  );
}

export const NextStep = ({ next }: { next: Go | null }) => (next ? <Link to={next.to} className="link row">{next.label}</Link> : null);

const STATES: Record<State, string> = { GOOD: 'Good', LOOK: 'Look here', UNKNOWN: 'Not known' };
/** In words, never only as a colour. */
export const Mark = ({ state }: { state: State }) => <span className={`mark ${state.toLowerCase()}`}>{STATES[state]}</span>;

/** One tip: why, the sum, one button, and two ways to say no. What he says is remembered, and the next tips fit him better. */
export function TipCard({ tip, start }: { tip: Tip; start?: boolean }) {
  const { busy, error, save } = useSave();
  const go = useNavigate();
  const { act } = tip;
  const hide = (answer: 'LATER' | 'WRONG') => save(() => answerTip(tip.key, answer), tip.danger ? 'Hidden until tomorrow' : answer === 'LATER' ? 'Hidden for 2 weeks' : 'Thanks. I will show it less', { undo: () => undoTip(tip.key) });
  const use = () => {
    if (act.type === 'OPEN') {
      void answerTip(tip.key, 'USED').catch(() => {}); // only for the order of later tips, so a failure does not matter
      return go(act.to!);
    }
    const work = act.type === 'LIMIT' ? () => api('/daily-limit', 'PUT', { amountPaise: act.paise }) : () => startChallenge({ kind: 'LESS', categoryId: act.categoryId, target: act.paise! });
    return save(async () => { await work(); await answerTip(tip.key, 'USED'); }, act.type === 'LIMIT' ? 'Daily limit saved' : 'Your week has started');
  };
  return (
    <Fold icon={tip.icon} title={<Say>{tip.title}</Say>} text={<Say>{tip.text}</Say>} start={start}>
      {tip.sum.length > 0 && <Sum lines={tip.sum} />}
      <Problem text={error} />
      <div className="acts">
        <button type="button" className="chip small on" disabled={busy} onClick={use}><Say>{act.label}</Say></button>
        <button type="button" className="link" disabled={busy} onClick={() => hide('LATER')}>Not now</button>
        {!tip.danger && <button type="button" className="link" disabled={busy} onClick={() => hide('WRONG')}>Not useful</button>}
      </div>
    </Fold>
  );
}
