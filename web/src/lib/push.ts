import { api, ApiError } from './api';

export type NotifyState = 'NONE' | 'OFF' | 'ON' | 'BLOCKED';
const worker = async () => ('serviceWorker' in navigator && 'PushManager' in window && 'Notification' in window ? navigator.serviceWorker.getRegistration() : undefined);

export async function notifyState(): Promise<NotifyState> {
  const w = await worker();
  if (!w) return 'NONE';
  if (Notification.permission === 'denied') return 'BLOCKED';
  return (await w.pushManager.getSubscription()) ? 'ON' : 'OFF';
}

export async function notifyOn() {
  const w = await worker();
  if (!w) return;
  // Asked right after his tap, or the phone does not show the question.
  if ((await Notification.requestPermission()) !== 'granted') throw new ApiError(400, 'BLOCKED', 'Your phone said no. Allow it in your phone settings.');
  const { key } = await api<{ key: string }>('/push/key');
  let sub: PushSubscription;
  try {
    sub = await w.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: key });
  } catch {
    throw new ApiError(0, 'PUSH', 'The notification service did not answer. Try again.');
  }
  const { endpoint, keys } = sub.toJSON();
  try {
    await api('/push/on', 'POST', { endpoint, ...keys });
  } catch (e) {
    await sub.unsubscribe();
    throw e;
  }
}

export async function notifyOff() {
  const sub = await (await worker())?.pushManager.getSubscription();
  if (!sub) return;
  await api('/push/off', 'POST', { endpoint: sub.endpoint });
  await sub.unsubscribe();
}
