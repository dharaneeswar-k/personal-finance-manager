/** "Smaller" fits more on a phone's screen, like zooming out. The design itself does not change. Kept on this phone only. */
const KEY = 'small';
const SCALE = 0.9;

/** A computer ignores the page's width setting. There Ctrl and - does the same. */
export const canResize = () => window.matchMedia('(pointer: coarse)').matches;
export const isSmall = () => { try { return localStorage.getItem(KEY) === 'on'; } catch { return false; } };

export function setSmall(on: boolean) {
  try { localStorage.setItem(KEY, on ? 'on' : 'off'); } catch { /* private mode */ }
  show(on);
}

export function show(small = isSmall()) {
  const width = Math.round(Math.min(window.screen.width, window.screen.height) / SCALE);
  // The highest scale stops an iPhone from zooming in at every tap on a box.
  document.querySelector('meta[name=viewport]')?.setAttribute('content', small && canResize()
    ? `width=${width}, initial-scale=${SCALE}, maximum-scale=${SCALE}, viewport-fit=cover` : 'width=device-width, initial-scale=1, viewport-fit=cover');
  document.documentElement.classList.toggle('small', small && canResize());
}
