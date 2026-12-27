import { useQuery } from '@tanstack/react-query';
import { useEffect } from 'react';
import { Link } from 'react-router';
import { Amt, BackHeader, Wait } from '../components/ui';
import { api, queries } from '../lib/api';
import { dayName, dayOf, indiaToday } from '../lib/dates';
import type { Notice } from '../lib/plan';

export function Notifications() {
  const notices = useQuery({ queryKey: ['notices'], queryFn: () => api<Notice[]>('/notices'), staleTime: 0 });
  const unread = notices.data?.some((n) => n.unread) ?? false;
  useEffect(() => {
    if (unread) void api('/notices/read', 'POST').then(() => queries.invalidateQueries({ queryKey: ['home'], refetchType: 'all' })).catch(() => {});
  }, [unread]);
  return (
    <div className="screen">
      <BackHeader title="Notifications" />
      {!notices.data ? <Wait error={notices.error} retry={() => notices.refetch()} />
        : notices.data.length ? <div className="glass list">
          {notices.data.map((n) => (
            <Link key={n.id} to={n.link}>
              <div className="grow"><div className="label">{n.title}</div><Amt block className="soft">{n.body}</Amt></div>
              <span className="soft">{dayName(dayOf(n.at), indiaToday())}</span>
            </Link>
          ))}
        </div> : <div className="glass empty"><div className="label">All clear</div><p className="soft">Bill and budget reminders will show here.</p></div>}
    </div>
  );
}
