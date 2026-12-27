import { Link } from 'react-router';

export function NotFound() {
  return (
    <div className="screen">
      <div className="glass empty"><div className="label">There is nothing here</div><p className="soft">This page does not exist.</p><Link to="/" className="link row">Go to Home</Link></div>
    </div>
  );
}
