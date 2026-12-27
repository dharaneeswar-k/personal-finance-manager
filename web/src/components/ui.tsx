import { createContext, useCallback, useContext, useEffect, useId, useRef, useState, type ReactNode } from 'react';
import { Link, useNavigate } from 'react-router';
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

export const message = (e: unknown) => (e instanceof Error && e.message ? e.message : 'Something went wrong. Try again.');

export function BackHeader({ title, children }: { title: string; children?: ReactNode }) {
  const navigate = useNavigate();
  const back = () => (window.history.state?.idx > 0 ? navigate(-1) : navigate('/'));
  return (
    <header className="back-head">
      <button type="button" className="glass round" aria-label="Back" onClick={back}><Icon name="line-back" /></button>
      <h1 className="title">{title}</h1>
      {children}
    </header>
  );
}

const TABS = [['/', 'Home', 'line-home'], ['/history', 'History', 'line-history'], null, ['/plan', 'Plan', 'line-plan'], ['/reports', 'Reports', 'line-reports']] as const;

export function BottomBar({ current }: { current: string }) {
  const over = useSomethingBelow();
  return (
    <nav aria-label="Main" className={`glass bar${over ? ' over' : ''}`}>
      {TABS.map((tab) => tab
        ? <Link key={tab[0]} to={tab[0]} aria-current={tab[1] === current ? 'page' : undefined}><Icon name={tab[2]} />{tab[1]}</Link>
        : <Link key="add" to="/add" className="plus" aria-label="Add a transaction"><Icon name="line-plus" /></Link>)}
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

export function Switch({ on, onChange, title, detail, disabled }: { on: boolean; onChange: (on: boolean) => void; title: string; detail?: string; disabled?: boolean }) {
  return (
    <button type="button" className="glass switch" role="switch" aria-checked={on} disabled={disabled} onClick={() => onChange(!on)}>
      <span><span className="block label">{title}</span>{detail && <span className="block soft">{detail}</span>}</span>
      <span className="track"><span /></span>
    </button>
  );
}

type BoxProps = { label: string; value: string; onChange: (v: string) => void; money?: boolean; type?: string; placeholder?: string; autoComplete?: string; maxLength?: number };
export function Box({ label, value, onChange, money, type = 'text', placeholder, autoComplete = 'off', maxLength }: BoxProps) {
  const id = useId();
  return (
    <div className={`glass box${money ? '' : ' text'}`}>
      <label htmlFor={id} className="block soft">{label}</label>
      <div className="value">
        {money && <span>₹</span>}
        <input id={id} type={type} inputMode={money ? 'decimal' : undefined} value={value} placeholder={placeholder} autoComplete={autoComplete} maxLength={maxLength}
          onChange={(e) => onChange(money ? e.target.value.replace(/[^0-9.,-]/g, '') : e.target.value)} />
      </div>
    </div>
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
