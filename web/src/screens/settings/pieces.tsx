import { useState, type ReactNode } from 'react';
import { Link } from 'react-router';
import { Icon } from '../../components/Icon';
import { Box, message, useToast } from '../../components/ui';
import { api, refreshAll } from '../../lib/api';
import { toInput, toPaise } from '../../lib/money';

export const Part = ({ title, children }: { title: string; children: ReactNode }) => <section className="stack"><h2 className="title">{title}</h2>{children}</section>;

/** A row that opens a page, with what is set now at its end. */
export const Go = ({ to, name, now }: { to: string; name: string; now?: ReactNode }) => (
  <Link to={to}><span className="label">{name}</span><span className="row soft">{now}<Icon name="line-chevron" /></span></Link>
);

export type Save = (path: string, method: string, body: unknown, done: string) => Promise<boolean>;

/** For small changes that are saved at once. Says what happened at the bottom of the screen, and true when it worked. */
export function useQuickSave(): Save {
  const toast = useToast();
  return async (path, method, body, done) => {
    try {
      await api(path, method, body);
      await refreshAll();
      toast({ text: done });
      return true;
    } catch (e) {
      toast({ text: message(e) });
      return false;
    }
  };
}

export function MoneyForm({ label, start, button, onSave, hidden, minus }: { label: string; start: number | null; button: string; onSave: (paise: number) => Promise<boolean>; hidden: boolean; minus?: boolean }) {
  const [text, setText] = useState<string | null>(null);
  const value = text ?? (start === null || hidden ? '' : toInput(start));
  const paise = toPaise(value);
  const ok = text !== null && paise !== null && (minus || paise >= 0) && paise !== start;
  return <>
    <Box money label={label} value={value} onChange={setText} placeholder={hidden ? 'Hidden' : '0'} />
    {ok && <button type="button" className="wide" onClick={async () => { if (await onSave(paise)) setText(null); }}>{button}</button>}
  </>;
}

export const Steps = ({ items }: { items: ReactNode[] }) =>
  <ol className="glass list">{items.map((s, i) => <li key={i} style={{ justifyContent: 'flex-start' }}><span className="label">{i + 1}</span><span>{s}</span></li>)}</ol>;
