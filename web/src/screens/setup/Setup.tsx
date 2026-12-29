import type { ReactNode } from 'react';
import { Link, Navigate, useNavigate, useParams } from 'react-router';
import { Icon } from '../../components/Icon';
import { BackHeader, useSave, Wait } from '../../components/ui';
import { api } from '../../lib/api';
import { nextOpen, useSetup, type SetupStep, type StepName } from '../../lib/setup';
import { Balances, BillsStep, LimitStep, SalaryStep } from './Money';
import { BackupStep, FaceStep, NotifyStep, SmsStep } from './Phone';

/** next: saved, so show the step after this one. */
export type StepProps = { next: () => void };
type Step = { icon: string; name: string; why: string; page: (p: StepProps) => ReactNode };

const STEPS: Record<StepName, Step> = {
  BALANCES: { icon: 'bank', name: 'Your balances', why: 'What is in each bank now', page: Balances },
  SALARY: { icon: 'income', name: 'Your salary', why: 'How much, and which day', page: SalaryStep },
  BILLS: { icon: 'bills', name: 'Rent, bills and EMIs', why: 'What you pay every month', page: BillsStep },
  LIMIT: { icon: 'undiyal', name: 'Your daily limit', why: 'What you can spend in a day', page: LimitStep },
  FACE: { icon: 'phone', name: 'Open it with your face', why: 'No typing', page: FaceStep },
  NOTIFY: { icon: 'calendar', name: 'Reminders', why: 'Before a bill is due', page: NotifyStep },
  SMS: { icon: 'cash', name: 'Payments by themselves', why: 'From your bank messages', page: SmsStep },
  BACKUP: { icon: 'safe', name: 'A backup', why: 'If the server is lost', page: BackupStep },
};
const MONEY: StepName[] = ['BALANCES', 'SALARY', 'BILLS', 'LIMIT'];
const address = (step: StepName) => `/setup/${step.toLowerCase()}`;

/** All steps with a tick. He can start anywhere, stop anywhere, and skip any. */
export function Setup() {
  const setup = useSetup();
  if (!setup.data) return <div className="screen"><BackHeader title="Set up your app" /><Wait error={setup.error} retry={() => setup.refetch()} /></div>;
  const steps = setup.data, next = nextOpen(steps), done = steps.filter((s) => s.done).length;
  const list = (items: SetupStep[]) => (
    <div className="glass list mt">{items.map((s) => (
      <Link key={s.step} to={address(s.step)} className="pic-row">
        <Icon name={STEPS[s.step].icon} />
        <span className="grow"><span className="block label cut">{STEPS[s.step].name}</span><span className="block soft cut">{STEPS[s.step].why}</span></span>
        {s.done ? <span className="mark good">Done</span> : s.skipped ? <span className="mark unknown">Skipped</span> : <Icon name="line-chevron" />}
      </Link>
    ))}</div>
  );
  return (
    <div className="screen">
      <BackHeader title="Set up your app" />
      <section className="card">
        <h2 className="card-label">{next ? `${done} of ${steps.length} done` : 'All set'}</h2>
        <div className="card-bar" role="img" aria-label={`${done} of ${steps.length} steps done`}><div style={{ width: `${(done / steps.length) * 100}%` }} /></div>
        <Link to={next ? address(next) : '/'} className="card-link">{next ? (done ? `Go on: ${STEPS[next].name}` : 'Start') : 'Open Home'}</Link>
      </section>
      <section><h2 className="title">So that the numbers are right</h2>{list(steps.filter((s) => MONEY.includes(s.step)))}</section>
      <section><h2 className="title">Less work for you</h2>{list(steps.filter((s) => !MONEY.includes(s.step)))}</section>
    </div>
  );
}

export function SetupPage() {
  const name = String(useParams().step).toUpperCase() as StepName;
  const setup = useSetup();
  const navigate = useNavigate();
  const { busy, save } = useSave();
  const step = STEPS[name];
  if (!step) return <Navigate to="/setup" replace />;
  if (!setup.data) return <div className="screen"><BackHeader title={step.name} /><Wait error={setup.error} retry={() => setup.refetch()} /></div>;
  const at = setup.data.findIndex((s) => s.step === name), now = setup.data[at]!;
  // Replaced, so that Back goes to the list and not through every step.
  const go = (steps: SetupStep[]) => { const to = nextOpen(steps, name); navigate(to ? address(to) : '/setup', { replace: true }); };
  const Page = step.page;
  return (
    <div className="screen">
      <BackHeader title={step.name} />
      <p className="soft">Step {at + 1} of {setup.data.length}. {step.why}.</p>
      <Page key={name} next={() => go(setup.data)} />
      {!now.done && (now.skipped
        ? <button type="button" className="link" disabled={busy} onClick={() => save(() => api(`/setup/${name}/skip`, 'DELETE'), 'It is open again')}>I want this one after all</button>
        : <button type="button" className="link" disabled={busy} onClick={() => save(() => api(`/setup/${name}/skip`, 'POST'), 'Skipped. You find it in Settings.', { after: () => go(setup.data) })}>I do not need this</button>)}
    </div>
  );
}
