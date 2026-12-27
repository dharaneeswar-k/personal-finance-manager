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
import { Login } from './screens/Login';
import { Settings } from './screens/Settings';
import { NotFound, Soon } from './screens/Soon';
import { Undiyal } from './screens/Undiyal';

// This branch is removed from the real build.
const ReferenceHome = import.meta.env.DEV ? lazy(() => import('./screens/Reference').then((m) => ({ default: m.ReferenceHome }))) : null;

export function App() {
  return (
    <QueryClientProvider client={queries}>
      <HideProvider>
        <ToastProvider>
          <BrowserRouter>
            <ToTop />
            <Routes>
              {ReferenceHome && <Route path="/__reference/home" element={<Suspense><ReferenceHome /></Suspense>} />}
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
      <Route path="/settings" element={<Settings />} />
      <Route path="/plan" element={<Soon tab="Plan" text="Budgets, bills, goals and investments will be here." />} />
      <Route path="/reports" element={<Soon tab="Reports" text="Your weekly, monthly and yearly reports will be here." />} />
      <Route path="/notifications" element={<Soon title="Notifications" text="No notifications. Bill and budget reminders will show here." />} />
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
