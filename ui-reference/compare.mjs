// Compares a built screen with its reference, in the same browser.
// Usage: node ui-reference/compare.mjs <home|investments|add-fd> <url-of-the-app-screen-with-reference-data> [output-folder]
// Needs: npm i -D playwright pixelmatch pngjs
import { chromium } from 'playwright';
import pixelmatch from 'pixelmatch';
import { PNG } from 'pngjs';
import fs from 'node:fs';
import http from 'node:http';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const here = path.dirname(fileURLToPath(import.meta.url));
// Each screen: frame height in the design, and words that prove the right screen loaded.
const SCREENS = {
  home: { height: 1922, proof: 'Left to spend today' },
  investments: { height: 1692, proof: 'Worth today' },
  'add-fd': { height: 976, proof: 'You get back' },
};
const name = process.argv[2];
const screen = SCREENS[name];
const url = process.argv[3];
const out = process.argv[4] ?? `ui-compare/${name}`;
const LIMIT = 0.001; // at most 0.1% of pixels may differ
if (!screen || !url) { console.error(`Give a screen (${Object.keys(SCREENS).join(', ')}) and the app URL.`); process.exit(2); }
fs.mkdirSync(out, { recursive: true });

const types = { '.html': 'text/html', '.css': 'text/css', '.woff2': 'font/woff2', '.svg': 'image/svg+xml' };
const server = http.createServer((q, r) => {
  const f = path.join(here, path.normalize(decodeURIComponent(q.url.split('?')[0])));
  if (!f.startsWith(here) || !fs.existsSync(f) || !fs.statSync(f).isFile()) { r.writeHead(404).end(); return; }
  r.writeHead(200, { 'content-type': types[path.extname(f)] ?? 'application/octet-stream' });
  fs.createReadStream(f).pipe(r);
});
await new Promise((ok) => server.listen(0, '127.0.0.1', ok));

const browser = await chromium.launch();
const shot = async (address, file) => {
  const page = await browser.newPage({ viewport: { width: 390, height: screen.height }, deviceScaleFactor: 2, reducedMotion: 'reduce' });
  const res = await page.goto(address, { waitUntil: 'networkidle' });
  const text = await page.evaluate(() => document.body.innerText);
  if (!res?.ok() || !text.includes(screen.proof)) {
    console.error(`FAIL: ${address} did not show the ${name} screen (HTTP ${res?.status()}).`);
    process.exit(1);
  }
  await page.evaluate(() => document.fonts.ready);
  await page.screenshot({ path: file, fullPage: true });
  await page.close();
  return PNG.sync.read(fs.readFileSync(file));
};
const a = await shot(`http://127.0.0.1:${server.address().port}/${name}.html`, path.join(out, 'reference.png'));
const b = await shot(url, path.join(out, 'app.png'));
await browser.close();
server.close();

if (a.width !== b.width || a.height !== b.height) {
  console.error(`FAIL: size differs. Reference ${a.width}x${a.height}, app ${b.width}x${b.height}.`);
  process.exit(1);
}
const diff = new PNG({ width: a.width, height: a.height });
const n = pixelmatch(a.data, b.data, diff.data, a.width, a.height, { threshold: 0.01, includeAA: true });
fs.writeFileSync(path.join(out, 'diff.png'), PNG.sync.write(diff));
const ratio = n / (a.width * a.height);
console.log(`${ratio <= LIMIT ? 'PASS' : 'FAIL'}: ${(ratio * 100).toFixed(3)}% of pixels differ (limit ${LIMIT * 100}%). See ${out}/diff.png`);
process.exit(ratio <= LIMIT ? 0 : 1);
