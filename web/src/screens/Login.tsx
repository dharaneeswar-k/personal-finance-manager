import { useState, type FormEvent } from 'react';
import { Icon } from '../components/Icon';
import { Box, message } from '../components/ui';
import { api, queries } from '../lib/api';

export function Login() {
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const submit = async (e: FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setError('');
    try {
      const me = await api('/auth/login', 'POST', { username, password });
      queries.removeQueries({ predicate: (q) => q.queryKey[0] !== 'me' });
      queries.setQueryData(['me'], me);
    } catch (err) {
      setError(message(err));
      setBusy(false);
    }
  };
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
    </form>
  );
}
