import { runInNewContext } from 'node:vm';
import { expect, test } from 'vitest';
import script from './money-backup.gs?raw';
import { nightlyScript } from './backup';

type Answer = { code: number; body?: string; name?: string };

/** Runs the real script with made-up Google services. */
function google(answers: (path: string) => Answer, drive: string[] = [], hour = '2') {
  const files = drive.map((name) => ({ name, size: 5, bin: false })), asked: string[] = [], log: string[] = [], triggers: string[] = ['nightlyBackup', 'other'];
  const file = (f: (typeof files)[number]) => ({ getName: () => f.name, getSize: () => f.size, setTrashed: () => { f.bin = true; } });
  const list = <T,>(items: T[]) => { let i = 0; return { hasNext: () => i < items.length, next: () => items[i++]! }; };
  const folder = {
    getFiles: () => list(files.filter((f) => !f.bin).map(file)),
    createFile: (b: { getName: () => string; getBytes: () => string }) => { const f = { name: b.getName(), size: b.getBytes().length, bin: false }; files.push(f); return file(f); },
  };
  const timer = (name: string) => { const t = { timeBased: () => t, atHour: () => t, everyDays: () => t, inTimezone: () => t, everyMinutes: () => t, create: () => { triggers.push(name); } }; return t; };
  const context = {
    console: { log: (t: string) => log.push(t) },
    DriveApp: { getFoldersByName: () => list([folder]), createFolder: () => folder },
    ScriptApp: { getProjectTriggers: () => triggers.map((name) => ({ getHandlerFunction: () => name, name })), deleteTrigger: (t: { name: string }) => triggers.splice(triggers.indexOf(t.name), 1), newTrigger: timer },
    Utilities: { sleep: () => { log.push('slept'); }, formatDate: () => hour },
    UrlFetchApp: { fetch: (url: string, o: { headers?: { Authorization: string }; payload?: string }) => {
      const path = url.replace('https://money.example', '');
      asked.push(`${path} ${o.headers?.Authorization ?? '-'}${o.payload ? ` ${o.payload}` : ''}`);
      const a = answers(path);
      return {
        getResponseCode: () => a.code, getHeaders: () => (a.name ? { 'Content-Disposition': `attachment; filename="${a.name}"` } : {}),
        getBlob: () => { let name = ''; const b = { setName: (n: string) => { name = n; return b; }, getName: () => name, getBytes: () => a.body ?? '' }; return b; },
      };
    } },
  };
  const run = (call: string, awake = false) => runInNewContext(`(() => {${nightlyScript('https://money.example', 'k1', awake)}\n${call}})()`, context);
  return { run, asked, log, triggers, kept: () => files.filter((f) => !f.bin).map((f) => f.name).sort() };
}

const good = (path: string): Answer => (path === '/api/nightly-backup' ? { code: 200, body: 'locked!', name: 'money-2027-01-10.moneybackup' } : { code: 200 });

test('it saves the file, then says so', () => {
  const g = google(good, ['money-2027-01-10.moneybackup', 'my own notes.txt']);
  g.run('startBackup()');
  expect(g.asked).toEqual(['/api/nightly-backup Bearer k1', '/api/nightly-backup/done Bearer k1 {"bytes":7}']);
  expect(g.kept()).toEqual(['money-2027-01-10.moneybackup', 'my own notes.txt']);
  expect(g.triggers).toEqual(['other', 'nightlyBackup']);
  g.run('startBackup()', true);
  expect(g.triggers).toEqual(['other', 'nightlyBackup', 'keepAwake']);
});

test('it waits for a sleeping server, but not for a wrong key', () => {
  let n = 0;
  const slow = google((p) => (p === '/api/nightly-backup' && ++n < 3 ? { code: 502 } : good(p)));
  slow.run('nightlyBackup()');
  expect(slow.log.filter((l) => l === 'slept')).toHaveLength(2);
  expect(slow.kept()).toHaveLength(1);

  const old = google(() => ({ code: 401 }));
  expect(() => old.run('nightlyBackup()')).toThrow('The key does not work any more');
  expect(old.asked).toHaveLength(1);

  // A page of something in between is never saved as a backup.
  const page = google(() => ({ code: 200, body: '<html>' }), ['money-2027-01-09.moneybackup']);
  expect(() => page.run('nightlyBackup()')).toThrow('not a backup');
  expect(page.kept()).toEqual(['money-2027-01-09.moneybackup']);
});

test('it keeps 7 days and 4 weeks', () => {
  const day = (i: number) => `money-${new Date(Date.UTC(2027, 0, 10 - i)).toISOString().slice(0, 10)}.moneybackup`;
  const g = google(good, Array.from({ length: 59 }, (_, i) => day(i + 1)));
  g.run('nightlyBackup()');
  // 10 January 2027 is a Sunday. The week before ends on 3 January.
  expect(g.kept()).toEqual([day(28), day(21), day(14), day(7), ...[6, 5, 4, 3, 2, 1, 0].map(day)]);
});

test('it keeps the server awake only in the day, and never asks the database for it', () => {
  const day = google(good, [], '7'), night = google(good, [], '23');
  day.run('keepAwake()');
  night.run('keepAwake()');
  expect(day.asked).toEqual(['/icon-192.png -']);
  expect(night.asked).toEqual([]);
});

test('the copy he gets is filled in, the one in the code is empty', () => {
  expect(script).toContain("const KEY = '';");
  expect(nightlyScript('https://money.example', 'k1', true)).toMatch(/const ADDRESS = 'https:\/\/money\.example';\nconst KEY = 'k1';\nconst KEEP_AWAKE = true;/);
});
