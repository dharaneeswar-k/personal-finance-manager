/**
 * slice emails -> Money app. Runs in your own Google account, every 5 minutes, with the phone locked or off.
 * It reads only slice's "Your UPI debit/credit transactions" emails. It never sends, changes or deletes an email.
 *
 * 1. Paste your key between the quotes below. It starts with Bearer.
 * 2. Choose "start" at the top and press Run. New payments from that moment are sent.
 */
const KEY = '';
const ADDRESS = 'https://money-demo-7u9n.onrender.com/api/ingest/sms';

const SEARCH = 'newer_than:3d {subject:"Your UPI debit transactions" subject:"Your UPI credit transactions"}';
const FROM_SLICE = /@(?:[\w-]+\.)*slice\.bank\.in>?$/i;

/** Run this one by hand, once. Running it again is safe. */
function start() {
  checkKey();
  const store = PropertiesService.getScriptProperties();
  if (!store.getProperty('from')) store.setProperty('from', String(Date.now()));
  ScriptApp.getProjectTriggers().filter((t) => t.getHandlerFunction() === 'sendNew').forEach((t) => ScriptApp.deleteTrigger(t));
  ScriptApp.newTrigger('sendNew').timeBased().everyMinutes(5).create();
  console.log('Started. New slice emails go to the Money app every 5 minutes.');
  look();
}

/** Shows what it finds, without sending anything. No amounts are printed. */
function look() {
  const found = sliceEmails();
  console.log(found.length + ' slice payment email(s) in the last 3 days.');
}

function sendNew() {
  const lock = LockService.getScriptLock();
  if (!lock.tryLock(1000)) return; // the last run is still busy
  try {
    checkKey();
    const store = PropertiesService.getScriptProperties();
    const from = Number(store.getProperty('from') || Date.now());
    const done = JSON.parse(store.getProperty('done') || '[]');
    for (const email of sliceEmails()) {
      if (email.getDate().getTime() < from || done.includes(email.getId())) continue;
      const answer = send(email);
      if (answer === 'later') return; // the server is waking up: the next run tries again
      done.push(email.getId());
      store.setProperty('done', JSON.stringify(done.slice(-300)));
    }
  } finally {
    lock.releaseLock();
  }
}

/** Oldest first. Anyone can copy a subject, so the sender must be slice's own domain. */
function sliceEmails() {
  const all = GmailApp.search(SEARCH, 0, 50).flatMap((thread) => thread.getMessages());
  const recent = all.filter((m) => /^Your UPI (?:debit|credit) transactions/i.test(m.getSubject()) && m.getDate().getTime() > Date.now() - 3 * 86400000);
  const ours = recent.filter((m) => FROM_SLICE.test(m.getFrom().trim()));
  recent.filter((m) => !ours.includes(m)).forEach((m) => console.log('Skipped, the sender is not @slice.bank.in: ' + m.getFrom()));
  return ours.sort((a, b) => a.getDate() - b.getDate());
}

function send(email) {
  const text = email.getPlainBody().replace(/\s+/g, ' ').split(/ Best,? Team /)[0].trim().slice(0, 1900);
  let answer;
  try {
    answer = UrlFetchApp.fetch(ADDRESS, {
      method: 'post',
      contentType: 'application/json',
      headers: { Authorization: KEY.trim() },
      payload: JSON.stringify({ text: text, at: email.getDate().toISOString() }),
      muteHttpExceptions: true,
    });
  } catch (e) {
    console.log('The Money app did not answer. It will be tried again.');
    return 'later';
  }
  const code = answer.getResponseCode();
  if (code === 401) throw new Error('The key does not work. Paste the new one at the top of this script.');
  if (code !== 202 && code !== 400) {
    console.log('The Money app was not ready (' + code + '). It will be tried again.');
    return 'later';
  }
  console.log(code === 202 ? 'Sent: ' + answer.getContentText() : 'The Money app could not take this email.');
  return 'done';
}

function checkKey() {
  if (!/^Bearer \S{20,}$/.test(KEY.trim())) throw new Error('Paste your key at the top of this script, between the quotes. It starts with Bearer.');
}
