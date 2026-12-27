// Draws the app icon and the start pictures from the approved pot icon. Run once: node web/make-icons.mjs
import { chromium } from 'playwright';
import { mkdirSync, readFileSync } from 'node:fs';

const here = new URL('.', import.meta.url).pathname;
const pot = readFileSync(`${here}../ui-reference/icons/undiyal.svg`, 'utf8');
export const PHONES = [[375, 667, 2], [414, 896, 2], [375, 812, 3], [414, 896, 3], [390, 844, 3], [428, 926, 3], [393, 852, 3], [430, 932, 3], [402, 874, 3], [440, 956, 3]];
mkdirSync(`${here}public/start`, { recursive: true });
const browser = await chromium.launch();
const draw = async (path, width, height, scale, size, back) => {
  const page = await browser.newPage({ viewport: { width, height }, deviceScaleFactor: scale });
  await page.setContent(`<style>body{margin:0;height:100vh;display:grid;place-items:center;background:${back}}svg{width:${size}px;height:${size}px}</style>${pot}`);
  await page.screenshot({ path: `${here}public/${path}` });
  await page.close();
};
const LIGHT = 'radial-gradient(circle at 18% 88%, #E2C6F6, transparent 62%), radial-gradient(circle at 88% 30%, #B9DBFB, transparent 60%), #ECEBFA';
await draw('icon-180.png', 180, 180, 1, 132, LIGHT);
await draw('icon-192.png', 192, 192, 1, 140, LIGHT);
await draw('icon-512.png', 512, 512, 1, 376, LIGHT);
await draw('icon-mask-512.png', 512, 512, 1, 300, LIGHT); // Android cuts the edges
for (const [w, h, s] of PHONES) await draw(`start/${w * s}x${h * s}.png`, w, h, s, 120, '#ECEBFA');
await browser.close();
