import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router';
import { BackHeader, Box, Problem, useSave } from '../../components/ui';
import { api } from '../../lib/api';
import { clearPhone } from '../../lib/offline';

/** Deletes everything he typed. The password is asked again, because there is no undo. */
export function Reset() {
  const [password, setPassword] = useState('');
  const { busy, error, save } = useSave();
  const navigate = useNavigate();
  const submit = (e: FormEvent) => {
    e.preventDefault();
    void save(async () => { await api('/settings/reset', 'POST', { password }); clearPhone(); }, 'Everything is fresh now', { after: () => navigate('/', { replace: true }) });
  };
  return (
    <form className="screen" onSubmit={submit}>
      <BackHeader title="Reset my data" />
      <section className="stack">
        <div className="glass thing">
          <div className="label loss">This deletes everything for good</div>
          <p className="soft under">All entries, balances, limits, bills, loans, cards, pay days, goals, people and investments. Your own accounts, categories and shops too. The app starts again like on the first day.</p>
        </div>
        <div className="glass thing">
          <div className="label">This stays</div>
          <p className="soft under">Your login, passkeys, notifications, the bank SMS key and the nightly backup.</p>
        </div>
        <Link to="/settings/backup" className="link">Make a backup first</Link>
        <Box label="Your password" type="password" value={password} onChange={setPassword} autoComplete="current-password" />
        <Problem text={error} />
      </section>
      <button type="submit" className="wide" disabled={busy || !password}>Delete everything and start fresh</button>
    </form>
  );
}
