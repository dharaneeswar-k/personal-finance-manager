import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { App } from './App';
import { startOffline } from './lib/offline';
import { show } from './lib/size';
import './fonts/fonts.css';
import './app.css';

show();
startOffline();
// Only the real build has it: it would keep old files while the code is being changed.
if (import.meta.env.PROD && 'serviceWorker' in navigator) void navigator.serviceWorker.register('/sw.js');

createRoot(document.getElementById('root')!).render(<StrictMode><App /></StrictMode>);
