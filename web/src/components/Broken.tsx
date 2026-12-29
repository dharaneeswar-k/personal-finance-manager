import { Component, type ErrorInfo, type ReactNode } from 'react';
import { api } from '../lib/api';

/** When a screen breaks he gets a way out instead of a white page, and the server's log says where it broke. Never what was on it. */
export class Broken extends Component<{ at: string; children: ReactNode }, { broken: boolean }> {
  state = { broken: false };

  static getDerivedStateFromError = () => ({ broken: true });

  /** Another address is another screen, so it gets a new chance. */
  componentDidUpdate(before: { at: string }) {
    if (this.state.broken && before.at !== this.props.at) this.setState({ broken: false });
  }

  componentDidCatch(error: Error, info: ErrorInfo) {
    const at = /[\w./-]+\.(?:js|tsx?)(?:\?[^:]*)?:\d+(?::\d+)?/.exec(error.stack ?? info.componentStack ?? '')?.[0];
    void api('/problems', 'POST', { kind: error.name, page: this.props.at, at }).catch(() => {});
  }

  render() {
    if (!this.state.broken) return this.props.children;
    return (
      <div className="screen centre">
        <div className="glass empty" role="alert">
          <div className="label">This screen broke</div>
          <p className="soft">Your entries are safe. Open it again. If it breaks each time, use another screen: the problem is in the server's log now.</p>
        </div>
        <button type="button" className="wide" onClick={() => window.location.reload()}>Open it again</button>
        <a href="/" className="chip">Go to Home</a>
      </div>
    );
  }
}
