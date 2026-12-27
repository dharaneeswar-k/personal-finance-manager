import { QueryClientProvider, useQuery } from '@tanstack/react-query';
import { lazy, Suspense, useEffect } from 'react';
import { BrowserRouter, Route, Routes, useLocation } from 'react-router';
import { HideProvider, ToastProvider, Wait } from './components/ui';
import { api, ApiError, queries, refreshAll } from './lib/api';
import { untilIndiaMidnight } from './lib/dates';
import { Add } from './screens/Add';
import { BankSms } from './screens/BankSms';
import { Check } from './screens/Check';
import { Entry } from './screens/Entry';
import { History } from './screens/History';
import { Home } from './screens/Home';
import { AddHolding } from './screens/invest/AddHolding';
import { FdPage } from './screens/invest/FdPage';
import { HoldingPage } from './screens/invest/HoldingPage';
import { AddFd, ChooseKind, Investments } from './screens/invest/Investments';
import { Login } from './screens/Login';
import { Reports } from './screens/Reports';
import { Settings } from './screens/Settings';
import { Notifications } from './screens/Notifications';
import { Afford } from './screens/plan/Afford';
import { BillForm, Bills } from './screens/plan/Bills';
import { BudgetForm, NewBudget } from './screens/plan/Budgets';
import { GoalForm, Goals } from './screens/plan/Goals';
import { People, PersonPage } from './screens/plan/People';
import { Plan } from './screens/plan/Plan';
import { YearPlan } from './screens/plan/Year';
import { Import } from './screens/Import';
import { NotFound } from './screens/NotFound';
import { Undiyal } from './screens/Undiyal';

// This branch is removed from the real build.
const Reference = import.meta.env.DEV ? lazy(() => import('./screens/Reference').then((m) => ({ default: m.Reference }))) : null;

export function App() {
  return (
    <QueryClientProvider client={queries}>
      <HideProvider>
        <ToastProvider>
          <BrowserRouter>
            <ToTop />
            <Routes>
              {Reference && ['home', 'investments', 'add-fd'].map((s) => <Route key={s} path={`/__reference/${s}`} element={<Suspense><Reference screen={s} /></Suspense>} />)}
              <Route path="*" element={<Private />} />
            </Routes>
          </BrowserRouter>
        </ToastProvider>
      </HideProvider>
    </QueryClientProvider>
  );
}

function Private() {
  const me = useQuery({
    queryKey: ['me'],
    staleTime: Infinity,
    queryFn: () => api<{ name: string }>('/auth/me').catch((e) => {
      if (e instanceof ApiError && e.status === 401) return null;
      throw e;
    }),
  });
  useNewDay();
  if (me.data === undefined) return <div className="screen"><Wait error={me.error} retry={() => me.refetch()} /></div>;
  if (me.data === null) return <Login />;
  return (
    <Routes>
      <Route path="/" element={<Home />} />
      <Route path="/add" element={<Add />} />
      <Route path="/history" element={<History />} />
      <Route path="/entry/:id" element={<Entry />} />
      <Route path="/undiyal" element={<Undiyal />} />
      <Route path="/check" element={<Check />} />
      <Route path="/settings/bank-sms" element={<BankSms />} />
      <Route path="/settings/import" element={<Import />} />
      <Route path="/settings" element={<Settings />} />
      <Route path="/plan" element={<Plan />} />
      <Route path="/budget/new" element={<NewBudget />} />
      <Route path="/budget/:id" element={<BudgetForm />} />
      <Route path="/plan/bills" element={<Bills />} />
      <Route path="/plan/bills/:id" element={<BillForm />} />
      <Route path="/plan/goals" element={<Goals />} />
      <Route path="/plan/goals/:id" element={<GoalForm />} />
      <Route path="/plan/people" element={<People />} />
      <Route path="/plan/people/:id" element={<PersonPage />} />
      <Route path="/plan/year" element={<YearPlan />} />
      <Route path="/plan/afford" element={<Afford />} />
      <Route path="/investments" element={<Investments />} />
      <Route path="/investments/add" element={<ChooseKind />} />
      <Route path="/investments/add-fd" element={<AddFd />} />
      <Route path="/investments/add/:kind" element={<AddHolding />} />
      <Route path="/investments/fd/:id" element={<FdPage />} />
      <Route path="/investments/:id" element={<HoldingPage />} />
      <Route path="/reports" element={<Reports />} />
      <Route path="/notifications" element={<Notifications />} />
      <Route path="*" element={<NotFound />} />
    </Routes>
  );
}

/** At midnight in India the day starts fresh, even if the app is left open. */
function useNewDay() {
  useEffect(() => {
    let timer: ReturnType<typeof setTimeout>;
    const wait = () => {
      timer = setTimeout(() => { refreshAll(); wait(); }, untilIndiaMidnight() + 1500);
    };
    wait();
    return () => clearTimeout(timer);
  }, []);
}

function ToTop() {
  const { pathname } = useLocation();
  useEffect(() => { window.scrollTo(0, 0); }, [pathname]);
  return null;
}
