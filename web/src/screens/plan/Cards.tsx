import { useEffect, useRef, useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router';
import { Icon } from '../../components/Icon';
import { Amt, BackHeader, Box, Chips, Problem, useBack, useSave, Wait } from '../../components/ui';
import { api, newKey } from '../../lib/api';
import { useCards, type Card, type CardBill, type CardDetails } from '../../lib/cards';
import { usable, useAccounts } from '../../lib/data';
import { dayMonth, fullDay, shortDay } from '../../lib/dates';
import { useInvestments, whole } from '../../lib/invest';
import { rupees, toInput, toPaise } from '../../lib/money';
import { inDays } from '../../lib/plan';

const TITLE = 'Credit cards';
const big = (paise: number) => `big ${rupees(paise).length > 8 ? 'long' : 'mid'}`;

export function Cards() {
  const cards = useCards();
  if (!cards.data) return <div className="screen"><BackHeader title={TITLE} /><Wait error={cards.error} retry={() => cards.refetch()} /></div>;
  const owed = cards.data.reduce((s, c) => s + Math.max(0, c.owedPaise), 0);
  return (
    <div className="screen">
      <BackHeader title={TITLE}><Link to="/plan/cards/new" className="glass round" aria-label="Add a card"><Icon name="line-plus" /></Link></BackHeader>
      {cards.data.length > 0 && <section className="card"><h2 className="card-label">You owe on cards</h2><Amt block className={big(owed)}>{rupees(owed)}</Amt></section>}
      {cards.data.length ? <div className="glass list">
        {cards.data.map((c) => (
          <Link key={c.id} to={`/plan/cards/${c.id}`} className="pic-row">
            <Icon name="credit-card" />
            <span className="grow"><span className="block label cut">{c.name}</span><CardLine card={c} /></span>
            <Amt className="list-amount">{rupees(Math.max(0, c.owedPaise))}</Amt>
          </Link>
        ))}
      </div> : <div className="glass empty"><div className="label">No cards yet</div><p className="soft">Add your card, also one that is backed by an FD. I show what you owe and remind you before the last day to pay.</p></div>}
      <Link to="/plan/cards/new" className="wide row centre">Add a card</Link>
    </div>
  );
}

/** The one thing to know about a card. */
export function CardLine({ card: { details: d } }: { card: Card }) {
  if (!d) return <span className="block soft">Add its limit and dates</span>;
  if (d.bill.openPaise > 0) return <span className={`block soft${d.bill.inDays < 0 ? ' loss' : ''}`}>Bill <Amt>{rupees(d.bill.openPaise)}</Amt>, {d.bill.inDays < 0 ? inDays(d.bill.inDays) : `due ${inDays(d.bill.inDays)}`}</span>;
  return <span className="block soft">{d.billPaid ? 'Last bill paid' : 'No bill to pay'}</span>;
}

function useCard() {
  const id = Number(useParams().id);
  const cards = useCards();
  const card = cards.data?.find((c) => c.id === id);
  const instead = !cards.data ? <Wait error={cards.error} retry={() => cards.refetch()} /> : <div className="glass empty"><div className="label">This card is not in your list</div></div>;
  return { card, instead: <div className="screen"><BackHeader title="Credit card" />{instead}</div> };
}

export function CardPage() {
  const { card, instead } = useCard();
  if (!card) return instead;
  return card.details ? <Open key={card.id} card={card} details={card.details} /> : <CardForm key={card.id} card={card} />;
}

function BillRow({ name, bill, text, late }: { name: string; bill: CardBill; text: string; late?: boolean }) {
  return <div><span className="cut"><span className="block label">{name}</span><span className={`block soft${late ? ' loss' : ''}`}>{text}</span></span><Amt className="list-amount">{rupees(bill.openPaise)}</Amt></div>;
}

function Open({ card: c, details: d }: { card: Card; details: CardDetails }) {
  const back = useBack();
  const { busy, error, save } = useSave();
  const owed = Math.max(0, c.owedPaise), extra = Math.max(0, -c.owedPaise);
  const pay = `Pay by ${dayMonth(d.bill.dueDate)}, ${inDays(d.bill.inDays)}`;
  return (
    <div className="screen">
      <BackHeader title={c.name} />
      <section className="card">
        <h2 className="card-label">{extra ? 'You paid extra' : 'You owe'}</h2>
        <Amt block className={big(extra || owed)}>{rupees(extra || owed)}</Amt>
        <div className="card-bar"><div style={{ width: `${Math.min(100, Math.round((owed / d.limitPaise) * 100))}%` }} /></div>
        <div className="card-line"><span>{d.leftPaise < 0 ? <>Over by <Amt>{rupees(-d.leftPaise)}</Amt></> : <><Amt>{rupees(d.leftPaise)}</Amt> left</>}</span><span>Limit <Amt>{rupees(d.limitPaise)}</Amt></span></div>
      </section>
      <div className="glass list">
        <BillRow name="This bill" bill={d.bill} late={d.bill.openPaise > 0 && d.bill.inDays < 0} text={d.bill.openPaise > 0 ? pay : d.billPaid ? 'Paid' : 'Nothing to pay'} />
        <BillRow name="Next bill" bill={d.next} text={`Comes on ${dayMonth(d.next.statementDate)}`} />
      </div>
      {owed > 0 && <PayBill key={`${d.bill.openPaise}-${owed}`} card={c} bill={d.bill.openPaise} />}
      {d.fd && <section>
        <h2 className="title">FD behind this card</h2>
        <div className="glass list mt">
          <Link to={`/investments/fd/${d.fd.id}`} className="pic-row">
            <Icon name="fixed-deposit" />
            <span className="grow"><span className="block label cut">{d.fd.name}</span><span className="block soft">{d.fd.inDays > 0 ? `Matures on ${fullDay(d.fd.maturityDate)}` : 'Has matured'}</span></span>
            <Amt className="list-amount">{rupees(whole(d.fd.valuePaise))}</Amt>
          </Link>
        </div>
        {d.fd.inDays <= 15 && <p className="note">Ask your bank what happens to this card when the FD ends.</p>}
      </section>}
      {d.fdGone && <p className="note">The FD behind this card is closed. Ask your bank if the card still works, then choose another FD in Change.</p>}
      <Problem text={error} />
      <div className="links">
        <Link className="link row" to={`/history?account=${c.id}`}>All entries</Link>
        <Link className="link row" to={`/plan/cards/${c.id}/change`}>Change</Link>
      </div>
      {c.owedPaise === 0 && <button type="button" className="link danger" disabled={busy} onClick={() => save(() => api(`/accounts/${c.id}`, 'PATCH', { active: false }), 'Card hidden', { after: () => back('/plan/cards'), undo: () => api(`/accounts/${c.id}`, 'PATCH', { active: true }) })}>Hide this card</button>}
    </div>
  );
}

function PayBill({ card: c, bill }: { card: Card; bill: number }) {
  const accounts = usable(useAccounts().data).filter((a) => a.type !== 'INVESTMENT' && a.type !== 'CARD');
  const { busy, error, setError, save } = useSave();
  const [amount, setAmount] = useState(toInput(bill || c.owedPaise));
  const [chosen, setChosen] = useState<number | null>(null);
  const key = useRef(newKey());
  const account = chosen ?? accounts[0]?.id ?? null;
  const paise = toPaise(amount);
  const form = useRef<HTMLFormElement>(null);
  const { hash } = useLocation();
  useEffect(() => { if (hash === '#pay') form.current?.scrollIntoView({ block: 'end' }); }, [hash]);
  const submit = () => {
    if (!paise || paise < 0) return setError('Type an amount above ₹0.');
    const options: Parameters<typeof save>[2] = { after: () => { key.current = newKey(); } };
    return save(async () => {
      const paid = await api<{ txnId: number; made: boolean }>(`/cards/${c.id}/pay`, 'POST', { accountId: account, amountPaise: paise, clientKey: key.current });
      // A payment the bank had already reported stays, so only a new entry can be undone.
      if (paid.made) options.undo = () => api(`/transactions/${paid.txnId}`, 'DELETE');
    }, 'Payment saved', options);
  };
  return (
    <form ref={form} className="stack to-end" onSubmit={(e) => { e.preventDefault(); void submit(); }}>
      <h2 className="title">Pay bill</h2>
      <p className="soft">Pay it in your bank app first, then note it here. It does not count as spending again.</p>
      <Box label="How much did you pay?" money value={amount} onChange={(v) => { setAmount(v); setError(''); }} />
      <Chips label="Paid from" small items={accounts} value={account} onChange={setChosen} />
      {!!paise && paise > 0 && paise < bill && <p className="soft"><Amt>{rupees(bill - paise)}</Amt> of this bill stays open. Banks add interest to that.</p>}
      <Problem text={error} />
      <button type="submit" className="wide" disabled={busy}>I paid it</button>
    </form>
  );
}

export function ChangeCard() {
  const { card, instead } = useCard();
  return card ? <CardForm key={card.id} card={card} /> : instead;
}

export function CardForm({ card }: { card?: Card }) {
  const back = useBack();
  const navigate = useNavigate();
  const d = card?.details;
  const start = { owed: card ? toInput(Math.max(0, card.owedPaise)) : '', bill: d ? toInput(d.bill.openPaise) : '' };
  const fds = useInvestments().data?.fixedDeposits ?? [];
  const { busy, error, setError, save } = useSave();
  const [name, setName] = useState(card?.name ?? '');
  const [limit, setLimit] = useState(d ? toInput(d.limitPaise) : '');
  const [owed, setOwed] = useState(start.owed);
  const [bill, setBill] = useState(start.bill);
  const [statement, setStatement] = useState(d ? String(d.statementDay) : '');
  const [due, setDue] = useState(d ? String(d.dueDay) : '');
  const [remind, setRemind] = useState(d?.remindDays ?? 3);
  const [fd, setFd] = useState(d?.fd?.id ?? 0);
  const day = (text: string) => /^\d{1,2}$/.test(text) && Number(text) >= 1 && Number(text) <= 31;
  const submit = () => {
    const limitPaise = toPaise(limit), owedPaise = owed.trim() ? toPaise(owed) : 0, billPaise = bill.trim() ? toPaise(bill) : null;
    if (!name.trim()) return setError('Give the card a name.');
    if (!limitPaise || limitPaise < 0) return setError('Type the limit of the card.');
    if (owedPaise === null || owedPaise < 0 || (bill.trim() && (billPaise === null || billPaise < 0))) return setError('Type what you owe, or leave it empty.');
    if (!day(statement) || !day(due)) return setError('Type both days, from 1 to 31.');
    // On a change, only what he really changed is sent. The rest is counted from his entries.
    const body = {
      name, limitPaise, statementDay: Number(statement), dueDay: Number(due), remindDays: remind, fdId: fd || null,
      owedPaise: card && owed === start.owed ? null : owedPaise, billPaise: d && bill === start.bill ? null : billPaise,
    };
    return card ? save(() => api(`/cards/${card.id}`, 'PUT', body), 'Card saved', { after: () => (d ? back('/plan/cards') : undefined) })
      : save(() => api('/cards', 'POST', body), 'Card added', { after: () => navigate('/plan/cards', { replace: true }) });
  };
  const owes = (toPaise(owed) ?? 0) > 0;
  return (
    <form className="screen" onSubmit={(e) => { e.preventDefault(); void submit(); }}>
      <BackHeader title={d ? 'Change card' : card ? card.name : 'Add a card'} />
      <div className="stack">
        <Box label="Name" value={name} onChange={(v) => { setName(v); setError(''); }} maxLength={40} placeholder="FD card" />
        <Box label="Limit" money value={limit} onChange={(v) => { setLimit(v); setError(''); }} />
        <div className="halves"><Box label="Bill comes on day" number value={statement} onChange={(v) => { setStatement(v); setError(''); }} maxLength={2} placeholder="15" /><Box label="Pay by day" number value={due} onChange={(v) => { setDue(v); setError(''); }} maxLength={2} placeholder="5" /></div>
        <p className="soft">Both days are on your last bill, as statement date and due date.</p>
        <Box label="You owe on it now" money value={owed} onChange={(v) => { setOwed(v); setError(''); }} placeholder="0" />
        {owes && <>
          <Box label="Of that, still open on the last bill" money value={bill} onChange={(v) => { setBill(v); setError(''); }} />
          <p className="soft">Newer shopping comes on the next bill.{!d && !card && ' If you do not know, leave it empty and I count all of it as this bill.'}</p>
        </>}
      </div>
      {fds.length > 0 && <section><h2 className="label gap-under">FD behind this card</h2>
        <Chips label="FD behind this card" small value={fd} onChange={setFd} items={[{ id: 0, name: 'None' }, ...fds.map((f) => ({ id: f.id, name: `${f.name}, ${shortDay(f.maturityDate)}` }))]} /></section>}
      <section><h2 className="label gap-under">Remind me</h2><Chips label="Remind me" small value={remind} onChange={setRemind}
        items={[{ id: 0, name: 'On the day' }, { id: 1, name: '1 day before' }, { id: 3, name: '3 days before' }, { id: 7, name: '7 days before' }]} /></section>
      <p className="soft">I never need the card number, PIN or CVV.</p>
      <Problem text={error} />
      <button type="submit" className="wide" disabled={busy}>Save card</button>
    </form>
  );
}
