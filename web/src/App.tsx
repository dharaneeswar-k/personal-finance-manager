import { QueryClientProvider, useQuery } from '@tanstack/react-query';
import { lazy, Suspense, useEffect } from 'react';
import { BrowserRouter, Navigate, Route, Routes, useLocation } from 'react-router';
import { Broken } from './components/Broken';
import { Amt, HideProvider, ToastProvider, useToast, Wait } from './components/ui';
import { api, ApiError, queries, refreshAll } from './lib/api';
import { untilIndiaMidnight } from './lib/dates';
import { rupees } from './lib/money';
import { forget, useOffline } from './lib/offline';
import { Add } from './screens/Add';
import { Check } from './screens/Check';
import { AheadPage } from './screens/coach/AheadPage';
import { ChallengePage } from './screens/coach/ChallengePage';
import { Coach } from './screens/coach/Coach';
import { GoalsPage } from './screens/coach/GoalsPage';
import { HealthPage } from './screens/coach/HealthPage';
import { LearnedPage } from './screens/coach/LearnedPage';
import { SavePage } from './screens/coach/SavePage';
import { TipsPage } from './screens/coach/TipsPage';
import { WeekPage } from './screens/coach/WeekPage';
import { WhatIfPage } from './screens/coach/WhatIfPage';
import { WhyPage } from './screens/coach/WhyPage';
import { Entry } from './screens/Entry';
import { History } from './screens/History';
import { Home } from './screens/Home';
import { AddHolding } from './screens/invest/AddHolding';
import { FdPage } from './screens/invest/FdPage';
import { AddSip } from './screens/invest/AddSip';
import { HoldingPage } from './screens/invest/HoldingPage';
import { AddFd, ChooseKind, Investments } from './screens/invest/Investments';
import { SipCalculator } from './screens/invest/SipCalculator';
import { Sips } from './screens/invest/Sips';
import { Login } from './screens/Login';
import { Reports } from './screens/Reports';
import { Notifications } from './screens/Notifications';
import { CheckEmi, CheckNoCost } from './screens/loans/EmiCheck';
import { BankChange, CloseLoan, PayEarly } from './screens/loans/LoanChanges';
import { ChangeLoan, NewLoan } from './screens/loans/LoanForm';
import { LoanOrder } from './screens/loans/LoanOrder';
import { LoanPage } from './screens/loans/LoanPage';
import { Loans } from './screens/loans/Loans';
import { LoanTable } from './screens/loans/LoanTable';
import { Afford } from './screens/plan/Afford';
import { BillForm, Bills } from './screens/plan/Bills';
import { BudgetForm, NewBudget } from './screens/plan/Budgets';
import { BudgetsPage } from './screens/plan/BudgetsPage';
import { CardForm, CardPage, Cards, ChangeCard } from './screens/plan/Cards';
import { GoalForm, Goals } from './screens/plan/Goals';
import { People, PersonPage } from './screens/plan/People';
import { YearPlan } from './screens/plan/Year';
import { Plan } from './screens/Plan';
import { MySplit } from './screens/payday/MySplit';
import { PastMonths } from './screens/payday/PastMonths';
import { PayDay } from './screens/payday/PayDay';
import { StartNow } from './screens/payday/StartNow';
import { NotFound } from './screens/NotFound';
import { Accounts } from './screens/settings/Accounts';
import { Backup } from './screens/settings/Backup';
import { BankSms } from './screens/settings/BankSms';
import { Categories } from './screens/settings/Categories';
import { DailyLimit } from './screens/settings/DailyLimit';
import { Favourites } from './screens/settings/Favourites';
import { Import } from './screens/settings/Import';
import { Move } from './screens/settings/Move';
import { Nightly } from './screens/settings/Nightly';
import { NotifyPage } from './screens/settings/Notify';
import { Reset } from './screens/settings/Reset';
import { Safety } from './screens/settings/Safety';
import { Settings } from './screens/settings/Settings';
import { Shops } from './screens/settings/Shops';
import { Setup, SetupPage } from './screens/setup/Setup';
import { Undiyal } from './screens/Undiyal';
import { Worth } from './screens/Worth';

// This branch is removed from the real build.
const Reference = import.meta.env.DEV ? lazy(() => import('./screens/Reference').then((m) => ({ default: m.Reference }))) : null;

export function App() {
  return (
    <QueryClientProvider client={queries}>
      <HideProvider>
        <ToastProvider>
          <BrowserRouter>
            <ToTop />
            <OfflineLine />
            <Routes>
              {Reference && ['home', 'investments', 'add-fd'].map((s) => <Route key={s} path={`/__reference/${s}`} element={<Suspense><Reference screen={s} /></Suspense>} />)}
              <Route path="*" element={<Whole />} />
            </Routes>
          </BrowserRouter>
        </ToastProvider>
      </HideProvider>
    </QueryClientProvider>
  );
}

const Whole = () => <Broken at={useLocation().pathname}><Private /></Broken>;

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
      <Route path="/settings/reset" element={<Reset />} />
      <Route path="/settings/safety" element={<Safety />} />
      <Route path="/settings/limit" element={<DailyLimit />} />
      <Route path="/settings/accounts" element={<Accounts />} />
      <Route path="/settings/categories" element={<Categories />} />
      <Route path="/settings/favourites" element={<Favourites />} />
      <Route path="/settings/shops" element={<Shops />} />
      <Route path="/settings/notifications" element={<NotifyPage />} />
      <Route path="/settings/backup" element={<Backup />} />
      <Route path="/settings/backup/nightly" element={<Nightly />} />
      <Route path="/settings/backup/move" element={<Move />} />
      <Route path="/settings" element={<Settings />} />
      <Route path="/setup" element={<Setup />} />
      <Route path="/setup/:step" element={<SetupPage />} />
      <Route path="/budgets" element={<BudgetsPage />} />
      <Route path="/payday" element={<PayDay />} />
      <Route path="/payday/split" element={<MySplit />} />
      <Route path="/payday/now" element={<StartNow />} />
      <Route path="/payday/past" element={<PastMonths />} />
      <Route path="/plan" element={<Plan />} />
      <Route path="/coach" element={<Coach />} />
      <Route path="/coach/ahead" element={<AheadPage />} />
      <Route path="/coach/tips" element={<TipsPage />} />
      <Route path="/coach/health" element={<HealthPage />} />
      <Route path="/coach/week" element={<WeekPage />} />
      <Route path="/coach/learned" element={<LearnedPage />} />
      <Route path="/coach/why" element={<WhyPage />} />
      <Route path="/coach/save" element={<SavePage />} />
      <Route path="/coach/what-if" element={<WhatIfPage />} />
      <Route path="/coach/challenge" element={<ChallengePage />} />
      <Route path="/coach/goals" element={<GoalsPage />} />
      <Route path="/worth" element={<Worth />} />
      <Route path="/dues" element={<Navigate to="/plan" replace />} />
      <Route path="/budget/new" element={<NewBudget />} />
      <Route path="/budget/:id" element={<BudgetForm />} />
      <Route path="/plan/bills" element={<Bills />} />
      <Route path="/plan/bills/:id" element={<BillForm />} />
      <Route path="/plan/cards" element={<Cards />} />
      <Route path="/plan/cards/new" element={<CardForm />} />
      <Route path="/plan/cards/:id" element={<CardPage />} />
      <Route path="/plan/cards/:id/change" element={<ChangeCard />} />
      <Route path="/plan/loans" element={<Loans />} />
      <Route path="/plan/loans/new" element={<NewLoan />} />
      <Route path="/plan/loans/check" element={<CheckEmi />} />
      <Route path="/plan/loans/no-cost" element={<CheckNoCost />} />
      <Route path="/plan/loans/order" element={<LoanOrder />} />
      <Route path="/plan/loans/:id" element={<LoanPage />} />
      <Route path="/plan/loans/:id/change" element={<ChangeLoan />} />
      <Route path="/plan/loans/:id/early" element={<PayEarly />} />
      <Route path="/plan/loans/:id/close" element={<CloseLoan />} />
      <Route path="/plan/loans/:id/bank" element={<BankChange />} />
      <Route path="/plan/loans/:id/table" element={<LoanTable />} />
      <Route path="/plan/goals" element={<Goals />} />
      <Route path="/plan/goals/:id" element={<GoalForm />} />
      <Route path="/plan/people" element={<People />} />
      <Route path="/plan/people/:id" element={<PersonPage />} />
      <Route path="/plan/year" element={<YearPlan />} />
      <Route path="/plan/afford" element={<Afford />} />
      <Route path="/investments" element={<Investments />} />
      <Route path="/investments/add" element={<ChooseKind />} />
      <Route path="/investments/add-fd" element={<AddFd />} />
      <Route path="/investments/add/sip" element={<AddSip />} />
      <Route path="/investments/sips" element={<Sips />} />
      <Route path="/investments/sip-calculator" element={<SipCalculator />} />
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

/** Only there when something is wrong, so the designed screens stay as they are. */
function OfflineLine() {
  const { offline, waiting, refused } = useOffline();
  const toast = useToast();
  if (!offline && !waiting && !refused.length) return null;
  const entries = `${waiting} ${waiting === 1 ? 'entry waits' : 'entries wait'} on this phone.`;
  return (
    <div className="offline" role="status">
      {offline ? <span>You are offline. These are the last numbers I saw.{waiting > 0 && ` ${entries}`}</span> : waiting > 0 && <span>{entries}</span>}
      {refused.map((r) => <span key={r.clientKey}>An entry of <Amt>{rupees(r.amountPaise)}</Amt> was not accepted: {r.why} <button type="button" className="link" onClick={() => { forget(r.clientKey); toast({ text: 'Removed. Add it again.' }); }}>Remove it</button></span>)}
    </div>
  );
}

function ToTop() {
  const { pathname } = useLocation();
  useEffect(() => { window.scrollTo(0, 0); }, [pathname]);
  return null;
}
