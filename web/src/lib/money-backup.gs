/**
 * A copy of the Money app, every night, into a folder in your own Google Drive.
 * The file is locked. Only your password of the Money app opens it. Google can not read it, and this script can not either.
 *
 * 1. Save, choose "startBackup" at the top and press Run. The first copy is made at once.
 * 2. After that it runs by itself every night, also when your phone and laptop are off.
 *
 * It keeps the last 7 days and one for each of the 4 weeks before. Older ones go to the bin of your Drive.
 * It touches only the folder "Money backups".
 */
const ADDRESS = '';
const KEY = '';
const KEEP_AWAKE = false; // true: opens the app every 10 minutes from 7 am to 11 pm, so that a free server does not sleep

const FOLDER = 'Money backups';
const NAME = /^money-(\d{4})-(\d{2})-(\d{2})\.moneybackup$/;
const DAYS = 7, WEEKS = 4;

/** Run this one by hand, once. Running it again is safe. */
function startBackup() {
  // Google lets people untick single permissions. This asks again for any that is missing.
  if (ScriptApp.requireAllScopes) ScriptApp.requireAllScopes(ScriptApp.AuthMode.FULL);
  ScriptApp.getProjectTriggers().filter((t) => ['nightlyBackup', 'keepAwake'].includes(t.getHandlerFunction())).forEach((t) => ScriptApp.deleteTrigger(t));
  ScriptApp.newTrigger('nightlyBackup').timeBased().atHour(2).everyDays(1).inTimezone('Asia/Kolkata').create();
  if (KEEP_AWAKE) ScriptApp.newTrigger('keepAwake').timeBased().everyMinutes(10).create();
  nightlyBackup();
  console.log('Started. The next copy comes tonight between 2 and 3.');
}

function nightlyBackup() {
  const file = getFile();
  const folder = backupFolder();
  const old = files(folder).filter((f) => f.getName() === file.getName());
  const saved = folder.createFile(file);
  if (saved.getSize() !== file.getBytes().length) throw new Error('Google Drive did not keep the whole file. It is tried again tomorrow, or press Run now.');
  old.forEach((f) => f.setTrashed(true));
  tidy(folder);
  ask('/api/nightly-backup/done', { method: 'post', contentType: 'application/json', payload: JSON.stringify({ bytes: saved.getSize() }) });
  console.log('Saved ' + saved.getName() + ', ' + Math.ceil(saved.getSize() / 1024) + ' KB.');
}

/** A sleeping server needs a minute to wake up. */
function getFile() {
  for (let tries = 1; ; tries++) {
    try {
      const answer = ask('/api/nightly-backup', {});
      const blob = answer.getBlob();
      const name = /filename="?([^";]+)/.exec(header(answer, 'content-disposition') || '');
      if (!name || !NAME.test(name[1])) throw new Error('The answer was not a backup.');
      return blob.setName(name[1]);
    } catch (e) {
      if (e.final || tries === 6) throw e;
      console.log('Not ready yet, I try again in 30 seconds. ' + e.message);
      Utilities.sleep(30000);
    }
  }
}

function ask(path, options) {
  const answer = UrlFetchApp.fetch(ADDRESS + path, Object.assign({ headers: { Authorization: 'Bearer ' + KEY }, muteHttpExceptions: true }, options));
  const code = answer.getResponseCode();
  if (code === 200) return answer;
  const error = new Error(code === 401 ? 'The key does not work any more. Make a new script in the Money app: Settings, Backup, Every night.' : 'The Money app answered ' + code + '.');
  error.final = code === 401 || code === 429;
  throw error;
}

function header(answer, name) {
  const all = answer.getHeaders();
  return all[Object.keys(all).find((k) => k.toLowerCase() === name)];
}

function backupFolder() {
  const found = DriveApp.getFoldersByName(FOLDER);
  return found.hasNext() ? found.next() : DriveApp.createFolder(FOLDER);
}

function files(folder) {
  const all = [];
  for (const it = folder.getFiles(); it.hasNext();) all.push(it.next());
  return all.filter((f) => NAME.test(f.getName()));
}

function tidy(folder) {
  const keep = toKeep(files(folder).map((f) => f.getName()));
  files(folder).filter((f) => !keep.includes(f.getName())).forEach((f) => f.setTrashed(true));
}

/** The last 7, and the newest one of each of the 4 weeks before them. */
function toKeep(names) {
  const newest = [...new Set(names)].sort().reverse();
  const keep = newest.slice(0, DAYS), weeks = new Set();
  for (const name of newest.slice(DAYS)) {
    const [, y, m, d] = NAME.exec(name).map(Number);
    const week = Math.floor((Date.UTC(y, m - 1, d) / 86400000 + 3) / 7); // Monday to Sunday
    if (weeks.has(week) || weeks.size === WEEKS) continue;
    weeks.add(week);
    keep.push(name);
  }
  return keep;
}

/** Asks only for a picture, so your database can sleep. */
function keepAwake() {
  const hour = Number(Utilities.formatDate(new Date(), 'Asia/Kolkata', 'H'));
  if (hour < 7 || hour >= 23) return;
  try {
    UrlFetchApp.fetch(ADDRESS + '/icon-192.png', { muteHttpExceptions: true });
  } catch (e) {
    console.log('The app did not answer. ' + e.message);
  }
}
