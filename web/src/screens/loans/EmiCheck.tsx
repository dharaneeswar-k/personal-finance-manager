import { useState, type ReactNode } from 'react';
import { Link } from 'react-router';
import { RowList } from '../../components/RowList';
import { SumLine } from '../../components/SumLine';
import { Amt, BackHeader, Box, Problem, Switch, Wait } from '../../components/ui';
import { whole } from '../../lib/invest';
import { months as inMonths, percent, rate as asRate, useAsk, useAskFor, type EmiCheck as Check, type LoanSum, type NoCost } from '../../lib/loans';
import { commas, rupees, toPaise } from '../../lib/money';

const digits = (set: (v: string) => void) => (v: string) => set(v.replace(/\D/g, '').slice(0, 3));

/** The EMI, the real rate, and what it does to his own month. Numbers only: he decides. */
export function CheckEmi() {
  const [amount, setAmount] = useState('60,000');
  const [time, setTime] = useState('12');
  const [rate, setRate] = useState('14');
  const [emi, setEmi] = useState('');
  const [flat, setFlat] = useState(false);
  const [years, setYears] = useState(false);
  const paise = toPaise(amount) ?? 0, n = Number(time), r = rate.trim() ? percent(rate) : null, emiPaise = emi ? toPaise(emi) : null;
  const wrong = paise <= 0 ? 'Type an amount.' : !(n >= 1 && n <= 480) ? 'Type 1 to 480 months.' : rate.trim() && r === null ? 'Type a rate from 0 to 60%.' : r === null && !emiPaise ? 'Type the rate or the EMI.' : '';
  const known = emiPaise ? { emiPaise } : flat ? { flatRate: r } : { rate: r };
  const { data: sum, error } = useAsk<LoanSum>('/loans/sum', wrong ? null : { amountPaise: paise, months: n, ...known });
  const really = !!emiPaise || flat;
  return (
    <div className="screen">
      <BackHeader title="Can I take this EMI?" />
      <section className="stack">
        <div className="halves"><Box label="You borrow" money value={amount} onChange={(v) => setAmount(commas(v))} /><Box label="For" number unit="months" value={time} onChange={digits(setTime)} /></div>
        <div className="halves"><Box label="Rate a year" number unit="%" value={rate} onChange={(v) => { setRate(v.slice(0, 6)); setEmi(''); }} /><Box label="Or the EMI" money value={emi} onChange={(v) => { setEmi(commas(v)); if (v) { setRate(''); setFlat(false); } }} /></div>
        {!emiPaise && <Switch on={flat} onChange={setFlat} title="It is a flat rate" detail="Shops and bike dealers often tell this one" />}
      </section>
      {wrong || error ? <Problem text={wrong || error!.message} /> : !sum ? <Wait error={null} retry={() => {}} /> : <>
        <section className="card" aria-live="polite">
          <h2 className="card-label">EMI each month</h2>
          <Amt block className={`big ${rupees(sum.emiPaise).length > 8 ? 'long' : 'mid'}`}>{rupees(sum.emiPaise)}</Amt>
          <div className="fd-line">
            <div><div className="card-small">Interest in all</div><Amt block className="card-value">{rupees(whole(sum.interestPaise))}</Amt></div>
            <div><div className="card-small">{really ? 'The real rate' : 'You pay in all'}</div>{really ? <div className="card-value">{asRate(sum.rate)}</div> : <Amt block className="card-value">{rupees(whole(sum.totalPaise))}</Amt>}</div>
          </div>
        </section>
        {flat && <p className="soft">A flat rate counts interest on the full amount till the end, also on what you already paid back. So {asRate(r ?? 0)} flat is really {asRate(sum.rate)}.</p>}
        <Fits emi={sum.emiPaise} amount={paise} />
        <section>
          <h2 className="title">Shorter or longer</h2>
          <div className="glass list mt">
            {sum.others.map((o) => { const more = whole(o.interestPaise - sum.interestPaise); return <SumLine key={o.months} name={inMonths(o.months)} text={more === 0 ? 'The same interest' : <><Amt>{rupees(Math.abs(more))}</Amt> {more > 0 ? 'more' : 'less'} interest</>} amount={rupees(o.emiPaise)} />; })}
            {sum.years.length > 1 && <button type="button" className="link" aria-expanded={years} onClick={() => setYears(!years)}>{years ? 'Hide the years' : 'Year by year'}</button>}
          </div>
          {years && sum.years.length > 1 && <div className="glass thing table mt"><table className="numbers">
            <thead><tr><th>Year</th><th>You pay</th><th>Interest</th><th>Left</th></tr></thead>
            <tbody>{sum.years.map((y) => <tr key={y.year}><th scope="row">{y.year}</th><td><Amt>{rupees(whole(y.paidPaise))}</Amt></td><td><Amt>{rupees(whole(y.interestPaise))}</Amt></td><td><Amt>{rupees(whole(y.leftPaise))}</Amt></td></tr>)}</tbody>
          </table></div>}
        </section>
        <Link to={`/plan/loans/new?amount=${paise / 100}&months=${n}&${emiPaise ? `emi=${sum.emiPaise / 100}` : flat ? `emi=${sum.emiPaise / 100}&rate=${sum.rate}` : `rate=${r}`}`} className="wide">I took it, add this loan</Link>
      </>}
    </div>
  );
}

const ANSWER = { FITS: 'It fits your month', TIGHT: 'It is tight', TOO_MUCH: 'It does not fit your month' };

/** His month with the new EMI in it, every part shown. */
export function Fits({ emi, amount }: { emi: number; amount: number }) {
  const { data: c, error } = useAskFor<Check>(`/emi-check?emiPaise=${emi}&amountPaise=${amount}`);
  const [open, setOpen] = useState(false);
  if (!c) return <Wait error={error} retry={() => {}} />;
  if (c.answer === 'UNKNOWN') return (
    <section>
      <h2 className="title">Does it fit your month?</h2>
      <RowList rows={[
        ...(c.needsSalary ? [{ to: '/plan/bills/new?salary=1', icon: 'income', name: 'Add your salary', text: 'How much, and which day' }] : []),
        ...(c.needsLimit ? [{ to: '/settings/limit', icon: 'undiyal', name: 'Set your daily limit', text: 'What you can spend in a day' }] : []),
      ]} />
      <p className="note">Then I count your bills, EMIs, SIPs and spending with it.</p>
    </section>
  );
  const left = <Amt className="strong dark">{rupees(whole(Math.abs(c.leftPaise)))}</Amt>;
  const why: ReactNode = c.answer === 'TOO_MUCH' ? <>You would be short by {left} every month.</>
    : c.answer === 'FITS' ? <>{left} stays free every month. All your EMIs are {c.emiPercent}% of your income.</>
      : c.emiPercent > 40 ? <>All your EMIs would be {c.emiPercent}% of your income. Many banks stop at 40 to 50%.</> : <>Only {left} stays free every month, for anything you did not plan.</>;
  const parts = ([['Bills', 'Each month, yearly ones too', c.billsPaise], ['EMIs you have', 'All your loans', c.emisPaise], ['SIPs', 'Funds every month', c.sipsPaise], ['Goals and big costs', 'What you save for them', c.savingPaise],
    ['Other spending', c.weeks ? `Last ${c.weeks} weeks` : 'Your daily limit', c.spendingPaise]] as const).filter(([, , paise]) => paise > 0);
  return (
    <section>
      <h2 className="title">{ANSWER[c.answer]}</h2>
      <div className="glass thing mt"><div className="stack">
        <p className="soft">{why}</p>
        {c.answer !== 'FITS' && <p className="soft">{c.mostPaise > 0 ? <>An EMI up to <Amt className="strong dark">{rupees(c.mostPaise)}</Amt> fits well.</> : 'No new EMI fits well now.'}</p>}
        {c.saveMonths !== null && <p className="soft">Without a loan: save what is left, and you have <Amt className="strong dark">{rupees(amount)}</Amt> in {inMonths(c.saveMonths)}, with no interest.</p>}
        {c.havePaise > 0 && <p className="soft">If your salary stops, your money pays this EMI {Math.floor(c.havePaise / emi) > 99 ? 'more than 99' : Math.floor(c.havePaise / emi)} times, and nothing else.</p>}
        <div className="links"><button type="button" className="link" aria-expanded={open} onClick={() => setOpen(!open)}>{open ? 'Hide the sum' : 'How I get this'}</button></div>
      </div></div>
      {open && <>
        <div className="glass list mt">
          <SumLine name="Money in" text="Every month" amount={rupees(whole(c.incomePaise))} />
          {parts.map(([name, text, paise]) => <SumLine key={name} name={name} text={text} amount={rupees(-whole(paise))} />)}
          <SumLine name="This EMI" amount={rupees(-emi)} />
          <SumLine name={c.leftPaise < 0 ? 'Short' : 'Left'} text="Every month" amount={rupees(whole(c.leftPaise))} bad={c.leftPaise < 0} />
        </div>
        <p className="note">I say tight when less than a tenth of your income is left, or when all EMIs together are more than 40% of it.</p>
      </>}
    </section>
  );
}

/** "No-cost" EMI: the shop gives the interest back as a discount, and the rest still costs. */
export function CheckNoCost() {
  const [price, setPrice] = useState('30,000');
  const [time, setTime] = useState('6');
  const [rate, setRate] = useState('15');
  const [fee, setFee] = useState('199');
  const [lost, setLost] = useState('');
  const paise = toPaise(price) ?? 0, n = Number(time), r = percent(rate);
  const wrong = paise <= 0 ? 'Type the price.' : !(n >= 1 && n <= 60) ? 'Type 1 to 60 months.' : r === null ? 'Type a rate from 0 to 60%.' : '';
  const { data: c, error } = useAsk<NoCost>('/loans/no-cost', wrong ? null : { pricePaise: paise, months: n, rate: r, feePaise: toPaise(fee || '0') ?? 0, lostPaise: toPaise(lost || '0') ?? 0 });
  return (
    <div className="screen">
      <BackHeader title="Is no-cost EMI free?" />
      <section className="stack">
        <div className="halves"><Box label="Price" money value={price} onChange={(v) => setPrice(commas(v))} /><Box label="For" number unit="months" value={time} onChange={digits(setTime)} /></div>
        <div className="halves"><Box label="Bank's rate a year" number unit="%" value={rate} onChange={(v) => setRate(v.slice(0, 6))} /><Box label="Processing fee" money value={fee} onChange={(v) => setFee(commas(v))} placeholder="0" /></div>
        <Box label="Discount you lose if you take EMI" money value={lost} onChange={(v) => setLost(commas(v))} placeholder="0" />
        <p className="soft">The rate and the fee are in the small text of the offer. The lost discount is what you get if you pay all at once.</p>
      </section>
      {wrong || error ? <Problem text={wrong || error!.message} /> : !c ? <Wait error={null} retry={() => {}} /> : <>
        <section className="card" aria-live="polite">
          <h2 className="card-label">{c.totalPaise > 0 ? 'It really costs you' : 'It is free'}</h2>
          <Amt block className={`big ${rupees(whole(c.totalPaise)).length > 8 ? 'long' : 'mid'}`}>{rupees(whole(c.totalPaise))}</Amt>
          <div className="fd-line">
            <div><div className="card-small">EMI each month</div><Amt block className="card-value">{rupees(c.emiPaise)}</Amt></div>
            <div><div className="card-small">Like a loan at</div><div className="card-value">{asRate(c.realRate)}</div></div>
          </div>
        </section>
        <section>
          <h2 className="title">How I get this</h2>
          <div className="glass list mt">
            <SumLine name="Interest of the bank" text="The shop gives it back as a discount" amount={rupees(0)} />
            {c.gstPaise > 0 && <SumLine name="GST on that interest" text={<>18% of <Amt>{rupees(whole(c.interestPaise))}</Amt>, nobody gives it back</>} amount={rupees(c.gstPaise)} />}
            {c.feePaise > 0 && <SumLine name="Processing fee" text="Once" amount={rupees(c.feePaise)} />}
            {c.feeGstPaise > 0 && <SumLine name="GST on the fee" text="18%" amount={rupees(c.feeGstPaise)} />}
            {c.lostPaise > 0 && <SumLine name="Discount you lose" text="If you had paid all at once" amount={rupees(c.lostPaise)} />}
            <SumLine name="It costs you" amount={rupees(c.totalPaise)} />
          </div>
        </section>
        <Fits emi={c.emiPaise} amount={paise} />
        <Link to={`/plan/loans/new?amount=${paise / 100}&months=${n}&rate=0`} className="wide">I took it, add this loan</Link>
      </>}
    </div>
  );
}
