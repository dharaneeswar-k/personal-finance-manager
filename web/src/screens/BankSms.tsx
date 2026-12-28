import { useQuery } from '@tanstack/react-query';
import { useState, type ReactNode } from 'react';
import { BackHeader, message, useToast, Wait } from '../components/ui';
import { api, type SmsSetup } from '../lib/api';
import { dayName, dayOf, indiaToday, timeIn } from '../lib/dates';

const RESULTS: Record<string, string> = {
  saved: 'Saved as a payment', duplicate: 'I already had this one', ignored: 'Not a payment, so nothing was saved', 'to-check': 'Waiting in Payments to check',
};

/** The words come from his real messages. Whole words: "credited" worked on his iPhone, part of a word was never seen to. */
const WORDS = [['debited', 'ICICI, money out'], ['Dr Rs', 'Union Bank, money out'], ['credited', 'ICICI, money in'], ['Credited', 'Union Bank, money in']] as const;

export function BankSms() {
  const setup = useQuery({ queryKey: ['sms-setup'], queryFn: () => api<SmsSetup>('/sms/setup'), refetchInterval: 4000 });
  const toast = useToast();
  const [token, setToken] = useState<string | null>(null);
  const [sure, setSure] = useState(false);
  const [busy, setBusy] = useState(false);
  if (!setup.data) return <div className="screen"><BackHeader title="Set up bank SMS" /><Wait error={setup.error} retry={() => setup.refetch()} /></div>;
  const { ready, lastUsedAt, lastResult } = setup.data;
  const address = `${window.location.origin}/api/ingest/sms`;

  const make = async () => {
    if (ready && !sure) return setSure(true);
    setBusy(true);
    try {
      setToken((await api<{ token: string }>('/sms/token', 'POST')).token);
      setSure(false);
      await setup.refetch();
    } catch (e) {
      toast({ text: message(e) });
    } finally {
      setBusy(false);
    }
  };
  const copy = async (text: string, what: string) => {
    try {
      await navigator.clipboard.writeText(text);
      toast({ text: `${what} copied` });
    } catch {
      toast({ text: 'Copying did not work. Press and hold the text to copy it.' });
    }
  };

  return (
    <div className="screen">
      <BackHeader title="Set up bank SMS" />
      <div className="glass empty">
        <div className="label">{lastUsedAt ? 'Received' : ready ? 'No message yet' : 'Not set up yet'}</div>
        <p className="soft">{lastUsedAt ? `${dayName(dayOf(lastUsedAt), indiaToday())}, ${timeIn(lastUsedAt)}. ${RESULTS[lastResult ?? ''] ?? ''}` : ready ? 'Send a test from your iPhone. It shows here by itself.' : 'Your iPhone can send bank messages here, so payments are added by themselves.'}</p>
      </div>
      <section className="stack">
        <h2 className="title">1. Your address and key</h2>
        <Copy label="Address" text={address} onCopy={() => copy(address, 'Address')} />
        {token && <>
          <Copy label="Key" text={`Bearer ${token}`} onCopy={() => copy(`Bearer ${token}`, 'Key')} />
          <p className="soft">Copy the key now. It is shown only once. It can only send messages, never read your money.</p>
        </>}
        {!token && <button type="button" className="wide" disabled={busy} onClick={make}>{sure ? 'Yes, stop the old key' : ready ? 'Make a new key' : 'Make my key'}</button>}
        {sure && <p className="soft">Your Shortcut stops working until you put the new key in it.</p>}
      </section>
      <section className="stack">
        <h2 className="title">2. Automations on your iPhone</h2>
        <p className="soft">Make one for each of these words:</p>
        <div className="glass list">{WORDS.map(([word, use]) => <div key={word}><span><span className="block label">{word}</span><span className="block soft">{use}</span></span><button type="button" className="link" aria-label={`Copy ${word}`} onClick={() => copy(word, word)}>Copy</button></div>)}</div>
        <Steps items={[
          <>Open Shortcuts, then Automation, then +, then Message.</>,
          <>In "Message Contains", type the word. Leave the sender empty.</>,
          <>Choose "Run Immediately".</>,
          <>Add the action "Get Contents of URL" and paste the address.</>,
          <>Open its details. Method: POST. Add a header: Authorization, and paste the key.</>,
          <>Request Body: JSON. Add a text field named "text". Its value is the message (Shortcut Input).</>,
        ]} />
        <p className="soft">Names can differ a little between iOS versions. If a message is missed while the iPhone is locked, add that payment with +. slice sends emails, not SMS, so it needs its own setup.</p>
      </section>
      <section className="stack">
        <h2 className="title">3. Test it</h2>
        <p className="soft">Send yourself ₹1 between two of your banks. "Received" shows at the top of this page.</p>
      </section>
    </div>
  );
}

function Copy({ label, text, onCopy }: { label: string; text: string; onCopy: () => void }) {
  return (
    <div className="glass box line">
      <span style={{ minWidth: 0 }}><span className="block soft">{label}</span><span className="block" style={{ overflowWrap: 'anywhere', userSelect: 'all', WebkitUserSelect: 'all' }}>{text}</span></span>
      <button type="button" className="link" aria-label={`Copy ${label.toLowerCase()}`} onClick={onCopy}>Copy</button>
    </div>
  );
}

const Steps = ({ items }: { items: ReactNode[] }) =>
  <ol className="glass list">{items.map((s, i) => <li key={i} style={{ justifyContent: 'flex-start' }}><span className="label">{i + 1}</span><span>{s}</span></li>)}</ol>;
