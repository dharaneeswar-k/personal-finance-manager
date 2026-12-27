import { useQuery } from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import { BottomBar, Wait } from '../components/ui';
import { api, type HomeData } from '../lib/api';
import { HomeView } from './HomeView';

const SEEN = 'coin-seen';

export function Home() {
  const home = useQuery({ queryKey: ['home'], queryFn: () => api<HomeData>('/home') });
  const fresh = useFreshCoin(home.data);
  if (!home.data) return <div className="screen"><Wait error={home.error} retry={() => home.refetch()} /><BottomBar current="Home" /></div>;
  return <HomeView home={home.data} freshCoin={fresh} />;
}

/** The coin drops once a day, only when something new went in. */
function useFreshCoin(home?: HomeData) {
  const [fresh, setFresh] = useState(false);
  const day = home && (home.undiyal.yesterdayPaise ?? 0) > 0 ? home.date : null;
  useEffect(() => {
    if (!day) return;
    try {
      if (localStorage.getItem(SEEN) === day) return;
      localStorage.setItem(SEEN, day);
    } catch { return; }
    setFresh(true);
  }, [day]);
  return fresh;
}
