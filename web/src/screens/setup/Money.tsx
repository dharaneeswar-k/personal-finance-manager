import { useState } from 'react';
import { Link } from 'react-router';
import { Icon } from '../../components/Icon';
import { Amt, Box, Chips, DateBox, Problem, useHide, useSave, Wait } from '../../components/ui';
import { api, type Account } from '../../lib/api';
import { usable, useAccounts, useCategories } from '../../lib/data';
import { fullDay, indiaToday } from '../../lib/dates';
import { useLoans } from '../../lib/loans';
import { rupees, toInput, toPaise } from '../../lib/money';
import { usePayDay } from '../../lib/payday';
import { POT } from '../../lib/pot';
import { useBills } from '../../lib/plan';
import { PlanRows } from '../payday/pieces';
import { useSettings } from '../settings/DailyLimit';
import { AddAccount } from '../settings/Accounts';
import { useQuickSave } from '../settings/pieces';
import type { StepProps } from './Setup';

const Next = ({ busy, text = 'Save and go on' }: { busy?: boolean; text?: string }) => <button type="submit" className="wide" disabled={busy}>{text}</button>;

export function Balances({ next }: StepProps) {
  const accounts = useAccounts();
  const { hidden } = useHide();
  const { busy, error, setError, save } = useSave();
  const quick = useQuickSave();
  const [typed, setTyped] = useState<Record<number, string>>({});
  if (!accounts.data) return <Wait error={accounts.error} retry={() => accounts.refetch()} />;
  const mine = usable(accounts.data).filter((a) => a.type !== 'INVESTMENT' && a.type !== 'CARD');
  // What the bank said in its last message is the best guess. An account without any entry stays empty.
  const known = (a: Account) => (a.bankOffPaise !== null ? a.balancePaise + a.bankOffPaise : a.balancePaise || a.openingBalancePaise ? a.balancePaise : null);
  const value = (a: Account) => typed[a.id] ?? (hidden || known(a) === null ? '' : toInput(known(a)!));
  const submit = () => {
    const filled = mine.filter((a) => value(a).trim());
    if (filled.some((a) => toPaise(value(a)) === null)) return setError('One amount is not a number. Look again.');
    if (!filled.length) return hidden ? next() : setError('Type what is in at least one of them. 0 is fine too.');
    return save(async () => { for (const a of filled) await api(`/accounts/${a.id}`, 'PATCH', { balancePaise: toPaise(value(a)) }); }, 'Balances saved', { after: next });
  };
  return (
    <>
      <form className="stack" onSubmit={(e) => { e.preventDefault(); void submit(); }}>
        <p>Open your bank app and type what is in each one now.</p>
        {mine.map((a) => <Box key={a.id} label={a.name} money value={value(a)} placeholder={hidden ? 'Hidden' : '0'} onChange={(v) => { setTyped({ ...typed, [a.id]: v }); setError(''); }} />)}
        <Problem text={error} />
        <Next busy={busy} />
      </form>
      <section className="stack">
        <AddAccount save={quick} />
        <Link to="/settings/accounts" className="link">Hide or rename an account</Link>
      </section>
    </>
  );
}

export function SalaryStep({ next }: StepProps) {
  const accounts = useAccounts(), categories = useCategories(), bills = useBills();
  const { busy, error, setError, save } = useSave();
  const [amount, setAmount] = useState(''), [due, setDue] = useState('');
  const [chosen, setChosen] = useState<number | null>(null);
  if (!accounts.data || !categories.data || !bills.data) return <Wait error={accounts.error ?? categories.error ?? bills.error} retry={() => { void accounts.refetch(); void categories.refetch(); void bills.refetch(); }} />;
  const had = bills.data.filter((b) => b.moneyIn);
  if (had.length) {
    return (
      <form className="stack" onSubmit={(e) => { e.preventDefault(); next(); }}>
        <div className="glass list">{had.map((b) => <Link key={b.id} to={`/plan/bills/${b.id}`} className="pic-row"><Icon name={b.icon} /><span className="grow"><span className="block label cut">{b.name}</span><span className="block soft">Next on {fullDay(b.nextDue)}</span></span><Amt className="list-amount in">{rupees(b.amountPaise)}</Amt></Link>)}</div>
        <Next text="Go on" />
      </form>
    );
  }
  const banks = usable(accounts.data).filter((a) => a.type === 'BANK' || a.type === 'WALLET'), account = chosen ?? banks[0]?.id;
  const income = usable(categories.data).filter((c) => c.kind === 'INCOME'), category = income.find((c) => c.name === 'Salary') ?? income[0];
  const submit = () => {
    const paise = toPaise(amount);
    if (!paise || paise < 0) return setError('Type what comes to your bank, after tax.');
    if (!due) return setError('Choose the day it comes next.');
    if (!account || !category) return setError('Add a bank account first.');
    return save(() => api('/bills', 'POST', { name: 'Salary', amountPaise: paise, categoryId: category.id, accountId: account, repeats: 'MONTHLY', nextDue: due, remindDays: 0 }), 'Salary saved', { after: next });
  };
  return (
    <form className="stack" onSubmit={(e) => { e.preventDefault(); void submit(); }}>
      <Box label="What comes to your bank" money value={amount} onChange={(v) => { setAmount(v); setError(''); }} />
      <DateBox label="Next salary on" value={due} min={indiaToday()} onChange={(v) => { setDue(v); setError(''); }} />
      <h2 className="label">Into which bank?</h2>
      <Chips label="Into which bank?" small items={banks} value={account ?? null} onChange={setChosen} />
      <p className="soft">On that day I ask if it came, and help you to split it.</p>
      <Problem text={error} />
      <Next busy={busy} />
    </form>
  );
}

const COMMON = [['Rent', 'house'], ['Phone recharge', 'phone'], ['Wi-Fi', 'bills'], ['Electricity', 'bills']] as const;

export function BillsStep({ next }: StepProps) {
  const bills = useBills(), loans = useLoans();
  if (!bills.data || !loans.data) return <Wait error={bills.error ?? loans.error} retry={() => { void bills.refetch(); void loans.refetch(); }} />;
  const had = bills.data.filter((b) => !b.moneyIn), open = COMMON.filter(([name]) => !had.some((b) => b.name.toLowerCase() === name.toLowerCase()));
  return (
    <form className="stack" onSubmit={(e) => { e.preventDefault(); next(); }}>
      {(had.length > 0 || loans.data.open.length > 0) && <div className="glass list">
        {had.map((b) => <Link key={`b${b.id}`} to={`/plan/bills/${b.id}`} className="pic-row"><Icon name={b.icon} /><span className="grow label cut">{b.name}</span><Amt className="list-amount">{rupees(b.amountPaise)}</Amt></Link>)}
        {loans.data.open.map((l) => <Link key={`l${l.id}`} to={`/plan/loans/${l.id}`} className="pic-row"><Icon name="loan" /><span className="grow label cut">{l.name}</span><Amt className="list-amount">{rupees(l.next?.amountPaise ?? 0)}</Amt></Link>)}
      </div>}
      <h2 className="label">Add one</h2>
      <div className="glass list">
        {open.map(([name, icon]) => <Link key={name} to={`/plan/bills/new?name=${encodeURIComponent(name)}`} className="pic-row"><Icon name={icon} /><span className="grow label">{name}</span><Icon name="line-chevron" /></Link>)}
        <Link to="/plan/loans/new" className="pic-row"><Icon name="loan" /><span className="grow label">An EMI or a loan</span><Icon name="line-chevron" /></Link>
        <Link to="/plan/bills/new" className="pic-row"><Icon name="calendar" /><span className="grow label">Something else</span><Icon name="line-chevron" /></Link>
      </div>
      {had.length + loans.data.open.length > 0 && <Next text="That is all" />}
    </form>
  );
}

/** The sum of Pay day, so both say the same number. */
export function LimitStep({ next }: StepProps) {
  const pay = usePayDay(), settings = useSettings();
  const { hidden } = useHide();
  const { busy, error, setError, save } = useSave();
  const [typed, setTyped] = useState<string | null>(null);
  if (!pay.data || !settings.data) return <Wait error={pay.error ?? settings.error} retry={() => { void pay.refetch(); void settings.refetch(); }} />;
  const plan = pay.data.plan, guess = plan && plan.tooMuchPaise === 0 && plan.aDayPaise > 0 ? plan.aDayPaise : null;
  const start = settings.data.dailyLimitPaise ?? guess;
  const value = typed ?? (start === null || hidden ? '' : toInput(start));
  const submit = () => {
    const paise = toPaise(value);
    if (hidden && !value) return setError('Type your limit.');
    if (paise === null || paise <= 0) return setError('Type what you can spend in a day, for example 500.');
    return save(() => api('/daily-limit', 'PUT', { amountPaise: paise }), 'Daily limit saved', { after: next });
  };
  return (
    <form className="stack" onSubmit={(e) => { e.preventDefault(); void submit(); }}>
      {plan ? <>
        <h2 className="label">Where your next <Amt>{rupees(plan.salaryPaise)}</Amt> goes</h2>
        <PlanRows plan={plan} />
        {plan.tooMuchPaise > 0 && <p className="soft">Your bills are more than your salary. Look at the amounts again.</p>}
      </> : <p className="soft">With your salary and bills I can work this out for you. You can also just type a number.</p>}
      <Box label="What you can spend in a day" money value={value} placeholder={hidden ? 'Hidden' : '0'} onChange={(v) => { setTyped(v); setError(''); }} />
      <p className="soft">For food, travel, shopping and fun. Rent, bills and EMIs do not count. What you do not spend goes into your {POT} at midnight.</p>
      <Problem text={error} />
      <Next busy={busy} />
    </form>
  );
}
