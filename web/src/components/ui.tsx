import type { QueryKey } from '@tanstack/react-query';
import { createContext, useCallback, useContext, useEffect, useId, useRef, useState, type ReactNode } from 'react';
import { Link, useNavigate } from 'react-router';
import { refreshAll } from '../lib/api';
import { fullDay, nth } from '../lib/dates';
import { Icon } from './Icon';

/* Hidden amounts: remembered on this phone. */
const HideContext = createContext<{ hidden: boolean; toggle: () => void }>({ hidden: false, toggle: () => {} });
export const useHide = () => useContext(HideContext);
const KEY = 'hide-amounts';
const saved = () => { try { return localStorage.getItem(KEY) === 'on'; } catch { return false; } };

export function HideProvider({ children }: { children: ReactNode }) {
  const [hidden, setHidden] = useState(saved);
  useEffect(() => {
    document.documentElement.dataset.hide = hidden ? 'on' : 'off';
    try { localStorage.setItem(KEY, hidden ? 'on' : 'off'); } catch { /* private mode */ }
  }, [hidden]);
  return <HideContext value={{ hidden, toggle: () => setHidden((h) => !h) }}>{children}</HideContext>;
}

/** Every amount goes through here, so hiding also keeps it from screen readers. */
export function Amt({ children, className = '', block }: { children: ReactNode; className?: string; block?: boolean }) {
  const { hidden } = useHide();
  const Tag = block ? 'div' : 'span';
  return <Tag className={`amt ${className}`} aria-hidden={hidden || undefined}>{children}</Tag>;
}

/* Short messages, with Undo when there is something to undo. */
type Toast = { text: string; undo?: () => Promise<unknown> };
const ToastContext = createContext<(t: Toast) => void>(() => {});
export const useToast = () => useContext(ToastContext);

export function ToastProvider({ children }: { children: ReactNode }) {
  const [toast, setToast] = useState<Toast | null>(null);
  const [busy, setBusy] = useState(false);
  const timer = useRef<ReturnType<typeof setTimeout>>(undefined);
  const show = useCallback((t: Toast) => {
    clearTimeout(timer.current);
    setToast(t);
    timer.current = setTimeout(() => setToast(null), t.undo ? 7000 : 4000);
  }, []);
  const undo = async () => {
    setBusy(true);
    try {
      await toast!.undo!();
      show({ text: 'Undone' });
    } catch (e) {
      show({ text: message(e) });
    } finally {
      setBusy(false);
    }
  };
  return (
    <ToastContext value={show}>
      {children}
      <div role="status">
        {toast && <div className="toast"><span>{toast.text}</span>{toast.undo && <button type="button" disabled={busy} onClick={undo}>Undo</button>}</div>}
      </div>
    </ToastContext>
  );
}

/** gone: the thing on this screen that the save removes, so it is not read again. Runs one save at a time: button off while busy, a clear error when it fails, every screen fresh when it worked. */
export function useSave() {
  const toast = useToast();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const save = async (work: () => Promise<unknown>, done: string, options: { after?: () => void; gone?: QueryKey; undo?: () => Promise<unknown> } = {}) => {
    setBusy(true);
    setError('');
    try {
      await work();
      await refreshAll(options.gone);
      options.after?.();
      const { undo } = options;
      toast({ text: done, undo: undo && (() => undo().then(() => refreshAll())) });
    } catch (e) {
      setError(message(e));
    } finally {
      setBusy(false);
    }
  };
  return { busy, error, setError, save };
}

export const Problem = ({ text }: { text: string }) => (text ? <p className="error" role="alert">{text}</p> : null);

export const message = (e: unknown) => (e instanceof Error && e.message ? e.message : 'Something went wrong. Try again.');

/** Goes back inside the app. When the screen was opened directly, it goes to Home and never leaves the app. */
export function useBack() {
  const navigate = useNavigate();
  return (to = '/') => (window.history.state?.idx > 0 ? navigate(-1) : navigate(to, { replace: true }));
}

export function BackHeader({ title, children }: { title: string; children?: ReactNode }) {
  const back = useBack();
  return (
    <header className="back-head">
      <button type="button" className="glass round" aria-label="Back" onClick={() => back()}><Icon name="line-back" /></button>
      <h1 className="title">{title}</h1>
      {children}
    </header>
  );
}

export type Tab = { to: string; name: string; icon: string };
/** The menu he asked for on 29 December 2026: half of the tabs on each side of the +. settings: the button at the top of Home, from the day before. */
export const MenuContext = createContext<{ tabs: Tab[]; settings: boolean }>({
  tabs: [{ to: '/', name: 'Home', icon: 'line-home' }, { to: '/history', name: 'Spends', icon: 'line-history' }, { to: '/payday', name: 'Pay day', icon: 'line-dues' },
    { to: '/plan', name: 'Plan', icon: 'line-plan' }, { to: '/worth', name: 'Worth', icon: 'line-worth' }, { to: '/coach', name: 'Coach', icon: 'line-reports' }],
  settings: true,
});

/** current: the address of the tab this screen belongs to. */
export function BottomBar({ current }: { current: string }) {
  const over = useSomethingBelow();
  const { tabs } = useContext(MenuContext);
  const half = tabs.length / 2;
  const show = (t: Tab) => <Link key={t.to} to={t.to} aria-current={t.to === current ? 'page' : undefined}><Icon name={t.icon} />{t.name}</Link>;
  return (
    <nav aria-label="Main" className={`glass bar${half > 2 ? ' seven' : ''}${over ? ' over' : ''}`}>
      {tabs.slice(0, half).map(show)}
      <Link to="/add" className="plus" aria-label="Add a transaction"><Icon name="line-plus" /></Link>
      {tabs.slice(half).map(show)}
    </nav>
  );
}

/** True while the page still has content under the bar, so the bar can be less see-through. */
function useSomethingBelow() {
  const [below, setBelow] = useState(false);
  useEffect(() => {
    const check = () => setBelow(document.documentElement.scrollHeight - window.innerHeight - window.scrollY > 8);
    check();
    const size = new ResizeObserver(check);
    size.observe(document.body);
    window.addEventListener('scroll', check, { passive: true });
    window.addEventListener('resize', check);
    return () => {
      size.disconnect();
      window.removeEventListener('scroll', check);
      window.removeEventListener('resize', check);
    };
  }, []);
  return below;
}

export function Switch({ on, onChange, title, detail, disabled }: { on: boolean; onChange: (on: boolean) => void; title: string; detail?: ReactNode; disabled?: boolean }) {
  return (
    <button type="button" className="glass switch" role="switch" aria-checked={on} disabled={disabled} onClick={() => onChange(!on)}>
      <span><span className="block label">{title}</span>{detail && <span className="block soft">{detail}</span>}</span>
      <span className="track"><span /></span>
    </button>
  );
}

type BoxProps = { label: string; value: string; onChange: (v: string) => void; money?: boolean; number?: boolean; /** after the number: %, months */ unit?: string; type?: string; placeholder?: string; autoComplete?: string; maxLength?: number };
export function Box({ label, value, onChange, money, number, unit, type = 'text', placeholder, autoComplete = 'off', maxLength }: BoxProps) {
  const id = useId();
  return (
    <div className={`glass box${money || number ? '' : ' text'}`}>
      <label htmlFor={id} className="block soft">{label}</label>
      <div className="value">
        {money && <span>₹</span>}
        <input id={id} type={type} inputMode={money || number ? 'decimal' : undefined} value={value} placeholder={placeholder} autoComplete={autoComplete} maxLength={maxLength}
          onChange={(e) => onChange(number ? e.target.value.replace(/[^0-9.,]/g, '') : money ? e.target.value.replace(/[^0-9.,-]/g, '') : e.target.value)} />
        {unit && <span className={unit === '%' ? undefined : 'unit'}>{unit}</span>}
      </div>
    </div>
  );
}

/** The input itself lies over the whole box: an iPhone opens its calendar only for a tap on the input, never from code. */
export function DateBox({ label, value, onChange, min, max }: { label: string; value: string; onChange: (v: string) => void; min?: string; max?: string }) {
  return (
    <label className="glass box date">
      <span>{label}</span><span aria-hidden="true">{value ? fullDay(value) : 'Choose'}</span>
      <input type="date" value={value} min={min} max={max} onChange={(e) => onChange(e.target.value)}
        onClick={(e) => { if (window.matchMedia('(pointer: fine)').matches) try { e.currentTarget.showPicker(); } catch { /* it opens by itself */ } }} />
    </label>
  );
}

/** For what comes every month on the same day. A plain list, because he thinks "on the 5th", not of a date. */
export function DayBox({ label, value, onChange }: { label: string; value: number; onChange: (day: number) => void }) {
  return (
    <label className="glass box line"><span className="soft">{label}</span>
      <select value={value} onChange={(e) => onChange(Number(e.target.value))}>{Array.from({ length: 31 }, (_, i) => <option key={i} value={i + 1}>{nth(i + 1)}</option>)}</select>
    </label>
  );
}

export function Chips<T extends string | number>({ label, items, value, onChange, small }: { label: string; items: { id: T; name: string }[]; value: T | null; onChange: (v: T) => void; small?: boolean }) {
  return (
    <div role="group" aria-label={label} className="chips scroll">
      {items.map((i) => <button key={i.id} type="button" className={`chip${small ? ' small' : ''}`} aria-pressed={i.id === value} onClick={() => onChange(i.id)}>{i.name}</button>)}
    </div>
  );
}

export function CategoryStrip({ items, value, onChange, label = 'Category' }: { items: { id: number; name: string; icon: string }[]; value: number | null; onChange: (v: number) => void; label?: string }) {
  return (
    <div role="group" aria-label={label} className="strip">
      {items.map((c) => (
        <button key={c.id} type="button" className="cat" aria-pressed={c.id === value} onClick={() => onChange(c.id)}>
          <Icon name={c.icon} /><span className="cut">{c.name}</span>
        </button>
      ))}
    </div>
  );
}

/** Loading and error states for a whole screen. */
export function Wait({ error, retry }: { error: unknown; retry: () => void }) {
  return error
    ? <div className="glass empty" role="alert"><div className="label">This did not load</div><p className="soft">{message(error)}</p><button type="button" className="link" onClick={retry}>Try again</button></div>
    : <p className="soft" role="status">Loading…</p>;
}
