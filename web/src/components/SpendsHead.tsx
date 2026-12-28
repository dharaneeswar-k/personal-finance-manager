import { Link, useLocation } from 'react-router';

const PARTS = [['/history', 'History'], ['/budgets', 'Budgets'], ['/reports', 'Reports']] as const;

/** The top of the three screens behind Spends. */
export function SpendsHead() {
  const { pathname } = useLocation();
  return (
    <header className="stack">
      <h1 className="title">Spends</h1>
      <nav aria-label="Spends" className="glass parts">
        {PARTS.map(([to, name]) => <Link key={to} to={to} replace aria-current={to === pathname ? 'page' : undefined}>{name}</Link>)}
      </nav>
    </header>
  );
}
