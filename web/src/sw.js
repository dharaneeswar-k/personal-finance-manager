/* Keeps the app's own files, so it opens without a network, and shows notifications. No money data is kept here. */
import { cleanupOutdatedCaches, createHandlerBoundToURL, precacheAndRoute } from 'workbox-precaching';
import { NavigationRoute, registerRoute } from 'workbox-routing';

self.skipWaiting();
self.addEventListener('activate', (e) => e.waitUntil(self.clients.claim()));
cleanupOutdatedCaches();
precacheAndRoute(self.__WB_MANIFEST);
registerRoute(new NavigationRoute(createHandlerBoundToURL('index.html'), { denylist: [/^\/api\//, /^\/webauthn\//, /^\/login\/webauthn/] }));

self.addEventListener('push', (e) => {
  const { title, body, link } = e.data ? e.data.json() : { title: 'Money', body: 'Something new', link: '/notifications' };
  e.waitUntil(self.registration.showNotification(title, { body, icon: '/icon-192.png', data: { link } }));
});

self.addEventListener('notificationclick', (e) => {
  e.notification.close();
  // Only a page of this app, never another site.
  const url = new URL(e.notification.data?.link ?? '/', self.location.origin);
  const to = url.origin === self.location.origin ? url.href : self.location.origin;
  e.waitUntil(self.clients.matchAll({ type: 'window' }).then(async ([open]) => {
    if (!open) return self.clients.openWindow(to);
    await open.focus();
    return open.navigate(to);
  }));
});
