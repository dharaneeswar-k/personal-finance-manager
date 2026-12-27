import { defineConfig, devices } from '@playwright/test';

const phone = { viewport: { width: 390, height: 844 }, hasTouch: true, isMobile: true, deviceScaleFactor: 2 };
const webkit = process.env.WEBKIT === '1';

export default defineConfig({
  testDir: '.',
  outputDir: '../test-results',
  workers: 1, // one user, one database
  timeout: 30_000,
  use: { baseURL: process.env.STACK ?? 'http://localhost:5174', ignoreHTTPSErrors: true, reducedMotion: 'reduce', timezoneId: 'America/New_York' }, // a phone in another zone must still show India's day
  projects: [webkit ? { name: 'webkit', use: { ...devices['Desktop Safari'], ...phone } } : { name: 'chromium', use: { ...devices['Desktop Chrome'], ...phone, launchOptions: { args: process.env.STACK ? ['--ignore-certificate-errors'] : [] } } }],
  webServer: process.env.STACK ? [] : [
    { command: './server.sh', url: 'http://localhost:8082/api/health', timeout: 90_000, reuseExistingServer: true, gracefulShutdown: { signal: 'SIGTERM', timeout: 10_000 } },
    { command: 'npm run dev -w web -- --port 5174', cwd: '..', env: { API_URL: 'http://localhost:8082' }, url: 'http://localhost:5174', reuseExistingServer: true },
    // The real build, for what exists only there: the service worker.
    { command: 'npm run build -w web && npm exec -w web -- vite preview --port 5175 --strictPort', cwd: '..', env: { API_URL: 'http://localhost:8082' }, url: 'http://localhost:5175', reuseExistingServer: true },
  ],
});
