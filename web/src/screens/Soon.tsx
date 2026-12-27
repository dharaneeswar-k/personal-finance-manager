import { Link } from 'react-router';
import { BackHeader, BottomBar } from '../components/ui';

/** Screens that come in a later phase. */
export function Soon({ tab, title, text }: { tab?: string; title?: string; text: string }) {
  return (
    <div className="screen">
      {tab ? <h1 className="title">{tab}</h1> : <BackHeader title={title!} />}
      <div className="glass empty"><div className="label">{tab ? 'Not ready yet' : 'All clear'}</div><p className="soft">{text}</p></div>
      {tab && <BottomBar current={tab} />}
    </div>
  );
}

export function NotFound() {
  return (
    <div className="screen">
      <div className="glass empty"><div className="label">There is nothing here</div><p className="soft">This page does not exist.</p><Link to="/" className="link row">Go to Home</Link></div>
    </div>
  );
}
