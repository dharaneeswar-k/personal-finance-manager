import { useRef, useState } from 'react';
import { Link } from 'react-router';
import { Amt, BackHeader, Chips, message, Problem, useSave, Wait } from '../components/ui';
import { api, send } from '../lib/api';
import { usable, useAccounts } from '../lib/data';
import { dayName, indiaToday } from '../lib/dates';
import { rupees, signed } from '../lib/money';

type Line = { row: number; date: string | null; name: string; amountPaise: number; account: string | null; category: string | null; state: 'NEW' | 'SAME' | 'MAYBE' | 'PROBLEM'; why: string | null };
type Preview = { kind: 'SHEET' | 'NOTE'; needsAccount: boolean; lines: Line[]; newInPaise: number; newOutPaise: number };
type Source = { file?: File; text?: string };
const SHOWN = 100;

export function Import() {
  const accounts = useAccounts();
  const picker = useRef<HTMLInputElement>(null);
  const { busy, error, setError, save } = useSave();
  const [source, setSource] = useState<Source | null>(null);
  const [text, setText] = useState('');
  const [account, setAccount] = useState<number | null>(null);
  const [preview, setPreview] = useState<Preview | null>(null);
  const [reading, setReading] = useState(false);
  const [leaveOut, setLeaveOut] = useState<Set<number>>(new Set());
  const [alsoTake, setAlsoTake] = useState<Set<number>>(new Set());
  const [result, setResult] = useState<{ saved: number; toCheck: number } | null>(null);

  const form = (s: Source, accountId: number | null) => {
    const data = new FormData();
    if (s.file) data.append('file', s.file); else data.append('text', s.text ?? '');
    if (accountId) data.append('accountId', String(accountId));
    return data;
  };
  const read = async (s: Source, accountId: number | null) => {
    setSource(s); setAccount(accountId); setError(''); setReading(true); setResult(null);
    try {
      setPreview(await send<Preview>('/import/preview', form(s, accountId)));
      setLeaveOut(new Set()); setAlsoTake(new Set());
    } catch (e) {
      setPreview(null); setError(message(e));
    } finally {
      setReading(false);
    }
  };
  const flip = (set: Set<number>, row: number) => { const next = new Set(set); if (!next.delete(row)) next.add(row); return next; };

  if (!accounts.data) return <div className="screen"><BackHeader title="Import" /><Wait error={accounts.error} retry={() => accounts.refetch()} /></div>;
  if (result) {
    return (
      <div className="screen">
        <BackHeader title="Import" />
        <div className="glass empty"><div className="label">{result.saved} {result.saved === 1 ? 'entry' : 'entries'} saved</div>
          <p className="soft">{result.toCheck ? `${result.toCheck} need a category from you.` : 'All of them are sorted.'} Adding the same file again adds nothing.</p></div>
        <div className="stack">
          {result.toCheck > 0 && <Link to="/check" className="wide">Sort them now</Link>}
          <Link to="/history" className="chip">See them in History</Link>
        </div>
      </div>
    );
  }
  const by = (state: Line['state']) => preview?.lines.filter((l) => l.state === state) ?? [];
  const fresh = by('NEW'), maybe = by('MAYBE'), same = by('SAME'), wrong = by('PROBLEM');
  const count = fresh.length - leaveOut.size + alsoTake.size;
  const confirm = () => {
    let done = { saved: 0, toCheck: 0, ids: [] as number[] };
    const data = form(source!, account);
    for (const row of leaveOut) data.append('leaveOut', String(row));
    for (const row of alsoTake) data.append('alsoTake', String(row));
    return save(async () => { done = await send('/import/confirm', data); }, `${count} ${count === 1 ? 'entry' : 'entries'} saved`, {
      after: () => setResult(done),
      undo: () => api('/import/undo', 'POST', { ids: done.ids }).then(() => { setResult(null); setPreview(null); }),
    });
  };

  return (
    <div className="screen">
      <BackHeader title="Import" />
      <input ref={picker} type="file" hidden accept=".csv,.xlsx,.txt,text/csv,text/plain" aria-label="File"
        onChange={(e) => { const file = e.target.files?.[0]; e.target.value = ''; if (file) void read({ file }, null); }} />
      {!preview && <>
        <section className="stack">
          <h2 className="title">A file</h2>
          <p className="soft">A bank statement, your own sheet, or a file this app exported. CSV or Excel (.xlsx). Your sheet needs a row of names: Date, Amount, Category, Account, Note.</p>
          <button type="button" className="wide" disabled={reading} onClick={() => picker.current?.click()}>{reading ? 'Reading…' : 'Choose a file'}</button>
        </section>
        <section className="stack">
          <h2 className="title">Your "Spends 2027" note</h2>
          <label className="glass box text area"><span className="block soft">Paste the whole note. Each bank message is on its own line</span><textarea value={text} rows={6} autoComplete="off" onChange={(e) => { setText(e.target.value); setError(''); }} /></label>
          <button type="button" className="chip" disabled={reading || !text.trim()} onClick={() => read({ text }, null)}>Read this note</button>
        </section>
        <p className="soft">You see everything first. Nothing is saved until you say so. Messages with an OTP are skipped.</p>
      </>}
      {preview && <>
        {(preview.needsAccount || account !== null) && <section>
          <h2 className="label gap-under">Which account is this?</h2>
          <Chips label="Which account is this?" small items={usable(accounts.data).filter((a) => a.type !== 'INVESTMENT')} value={account} onChange={(id) => read(source!, id)} />
        </section>}
        {!(preview.needsAccount && account === null) && <>
          <section className="card">
            <h2 className="card-label">New entries</h2>
            <div className="big mid">{count}</div>
            <div className="card-line card-part"><span>Money in <Amt>{rupees(preview.newInPaise)}</Amt></span><span>Money out <Amt>{rupees(preview.newOutPaise)}</Amt></span></div>
            {same.length > 0 && <div className="card-line"><span>Already here, skipped</span><span className="amt">{same.length}</span></div>}
          </section>
          <Lines title="Do you have these already?" text="Same account and amount, a day apart at most. Tick the ones that are a different payment." lines={maybe} on={(l) => alsoTake.has(l.row)} flip={(l) => setAlsoTake(flip(alsoTake, l.row))} />
          <Lines title="These will be saved" text="Untick what you do not want." lines={fresh} on={(l) => !leaveOut.has(l.row)} flip={(l) => setLeaveOut(flip(leaveOut, l.row))} />
          <Lines title="I could not read these" text="They will not be saved. Add them by hand if you need them." lines={wrong} />
        </>}
        <div className="last stack">
          <Problem text={error} />
          {!(preview.needsAccount && account === null) && <button type="button" className="wide" disabled={busy || reading || count === 0} onClick={confirm}>{count ? `Save ${count} ${count === 1 ? 'entry' : 'entries'}` : 'Nothing new to save'}</button>}
          <button type="button" className="link" onClick={() => { setPreview(null); setSource(null); setAccount(null); setError(''); }}>Choose another file</button>
        </div>
      </>}
      {!preview && <Problem text={error} />}
    </div>
  );
}

function Lines({ title, text, lines, on, flip }: { title: string; text: string; lines: Line[]; on?: (l: Line) => boolean; flip?: (l: Line) => void }) {
  const [all, setAll] = useState(false);
  if (!lines.length) return null;
  const today = indiaToday();
  return (
    <section>
      <h2 className="title">{title}</h2>
      <p className="soft" style={{ marginTop: 4 }}>{text}</p>
      <div className="glass list mt">
        {(all ? lines : lines.slice(0, SHOWN)).map((l) => {
          const body = <>
            {on && <span className="tick" aria-hidden="true">{on(l) && <svg width="14" height="14" viewBox="0 0 14 14" fill="none" stroke="#fff" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round"><path d="M2 7.5 5.5 11 12 3.5" /></svg>}</span>}
            <span className="grow"><span className="block label cut">{l.name}</span><span className="block soft">{l.date ? dayName(l.date, today) : `Row ${l.row}`}{l.account && `, ${l.account}`}{l.category && `, ${l.category}`}</span>{l.why && l.state !== 'MAYBE' && <span className="block soft">{l.why}</span>}</span>
            {l.amountPaise !== 0 && <Amt className={`list-amount${l.amountPaise > 0 ? ' in' : ''}`}>{signed(l.amountPaise)}</Amt>}
          </>;
          return on ? <button key={l.row} type="button" role="checkbox" aria-checked={on(l)} onClick={() => flip!(l)}>{body}</button> : <div key={l.row}>{body}</div>;
        })}
      </div>
      {!all && lines.length > SHOWN && <button type="button" className="link" onClick={() => setAll(true)}>Show all {lines.length}</button>}
    </section>
  );
}
