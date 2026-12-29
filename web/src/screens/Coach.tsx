import { RowList } from '../components/RowList';
import { BottomBar } from '../components/ui';

export function Coach() {
  return (
    <div className="screen">
      <h1 className="title">Money coach</h1>
      <section>
        <h2 className="title">Ask with numbers</h2>
        <RowList rows={[
          { to: '/plan/afford', icon: 'shopping', name: 'Can I afford this?', text: 'What is really free to spend' },
          { to: '/plan/loans/check', icon: 'calculator', name: 'Can I take this EMI?', text: 'The real rate, and your month' },
        ]} />
      </section>
      <BottomBar current="/coach" />
    </div>
  );
}
