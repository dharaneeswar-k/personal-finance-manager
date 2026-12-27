import { useState, type FormEvent } from 'react';
import { Icon } from '../components/Icon';
import { Box, message } from '../components/ui';
import { api, queries } from '../lib/api';
import { canUsePasskey, passkeyLogin } from '../lib/passkey';

export function Login() {
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const enter = async (login: () => Promise<unknown>) => {
    setBusy(true);
    setError('');
    try {
      const me = await login();
      queries.removeQueries({ predicate: (q) => q.queryKey[0] !== 'me' });
      queries.setQueryData(['me'], me);
    } catch (err) {
      setError(message(err));
      setBusy(false);
    }
  };
  const submit = (e: FormEvent) => { e.preventDefault(); void enter(() => api('/auth/login', 'POST', { username, password })); };
  return (
    <form className="screen centre" onSubmit={submit}>
      <div className="stack">
        <span className="login-icon"><Icon name="undiyal" size={96} /></span>
        <h1 className="title" style={{ textAlign: 'center', marginBottom: 14 }}>Log in to your money</h1>
        <Box label="Username" value={username} onChange={setUsername} autoComplete="username" />
        <Box label="Password" type="password" value={password} onChange={setPassword} autoComplete="current-password" />
        {error && <p className="error" role="alert">{error}</p>}
      </div>
      <button type="submit" className="wide" disabled={busy || !username || !password}>Log in</button>
      {canUsePasskey() && <button type="button" className="link" disabled={busy} onClick={() => enter(passkeyLogin)}>Use Face ID or a passkey</button>}
    </form>
  );
}
