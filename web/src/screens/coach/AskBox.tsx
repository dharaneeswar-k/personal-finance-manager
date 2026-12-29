import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router';
import { Box, message, Problem } from '../../components/ui';
import { api } from '../../lib/api';
import type { Answer } from '../../lib/coach';
import { Say, Sum } from './pieces';

const EXAMPLES = ['How much did I spend this week?', 'Will my money last?', 'Can I buy shoes for 2000?', 'What if my salary stops?', 'Where can I save?'];

/** He types a question like he talks. The answer comes from his own entries, with its sum. */
export function AskBox() {
  const [text, setText] = useState('');
  const [answer, setAnswer] = useState<{ to: string; a: Answer } | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const ask = async (question: string, topic?: string) => {
    if (!question.trim()) return setError('Type a question first.');
    setBusy(true);
    setError('');
    try {
      setAnswer({ to: question, a: await api<Answer>('/coach/ask', 'POST', { text: question, topic }) });
    } catch (e) {
      setError(message(e));
    } finally {
      setBusy(false);
    }
  };
  const a = answer?.a, shown = useRef<HTMLDivElement>(null);
  // The keyboard goes away and the whole answer comes above the bottom bar.
  useEffect(() => {
    if (!answer) return;
    if (document.activeElement instanceof HTMLInputElement) document.activeElement.blur();
    shown.current?.scrollIntoView({ block: 'nearest', behavior: 'smooth' });
  }, [answer]);
  return (
    <section className="stack">
      <h2 className="title">Ask me anything</h2>
      <form className="ask" onSubmit={(e) => { e.preventDefault(); void ask(text); }}>
        <Box label="Your question" value={text} maxLength={200} placeholder="Swiggy last month?" onChange={(v) => { setText(v); setError(''); }} />
        <button type="submit" className="chip on" disabled={busy}>Ask</button>
      </form>
      <Problem text={error} />
      <div aria-live="polite" className="live" ref={shown}>
        {a && <div className="glass thing">
          <p className="soft">{answer.to}</p>
          <h3 className="title under"><Say>{a.title}</Say></h3>
          {a.text && <p className="soft under"><Say>{a.text}</Say></p>}
          {a.sum.length > 0 && <Sum lines={a.sum} />}
          {(a.links.length > 0 || a.others.length > 0) && <div className="acts">
            {a.links.map((l) => <Link key={l.to} to={l.to} className="chip small">{l.label}</Link>)}
            {a.others.map((o) => <button key={o.topic} type="button" className="chip small" disabled={busy} onClick={() => { if (a.topic) { setText(o.question); void ask(o.question); } else void ask(answer.to, o.topic); }}>{o.question}</button>)}
          </div>}
        </div>}
      </div>
      <div role="group" aria-label="Questions to try" className="chips scroll">
        {EXAMPLES.map((q) => <button key={q} type="button" className="chip small" disabled={busy} onClick={() => { setText(q); void ask(q); }}>{q}</button>)}
      </div>
    </section>
  );
}
