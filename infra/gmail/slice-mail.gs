/**
 * slice emails -> Money app. Runs in your own Google account, every 5 minutes, with the phone locked or off.
 * It reads only slice's "Your UPI debit/credit transactions" emails. It never sends, changes or deletes an email.
 *
 * 1. Paste your key between the quotes below. It starts with Bearer.
 * 2. Save, choose "start" at the top and press Run. New payments from that moment are sent.
 * 3. "start" keeps the key in this project's settings. You can then empty the quotes and save again,
 *    so the key is not in a screenshot.
 *
 * The log (Executions, on the left) says what happened to each email. It never has an amount or a name.
 */
const KEY = '';
const ADDRESS = 'https://money-demo-7u9n.onrender.com/api/ingest/sms';

const SEARCH = 'newer_than:3d {subject:"Your UPI debit transactions" subject:"Your UPI credit transactions"}';
const FROM_SLICE = /@(?:[\w-]+\.)*slice\.bank\.in>?$/i;

/** Run this one by hand, once. Running it again is safe. */
function start() {
  // Google lets people untick single permissions. This asks again for any that is missing.
  if (ScriptApp.requireAllScopes) ScriptApp.requireAllScopes(ScriptApp.AuthMode.FULL);
  const store = PropertiesService.getScriptProperties();
  if (KEY.trim()) store.setProperty('key', KEY.trim());
  key();
  if (!store.getProperty('from')) store.setProperty('from', String(Date.now()));
  ScriptApp.getProjectTriggers().filter((t) => t.getHandlerFunction() === 'sendNew').forEach((t) => ScriptApp.deleteTrigger(t));
  ScriptApp.newTrigger('sendNew').timeBased().everyMinutes(5).create();
  console.log('Started. New slice emails go to the Money app every 5 minutes.');
  sendNew();
}

/** Shows what it finds, without sending anything. */
function look() {
  const found = sliceEmails();
  console.log(found.length + ' slice payment email(s) in the last 3 days.');
  if (found.length) console.log('The newest came at ' + time(found[found.length - 1].getDate()) + '.');
}

function sendNew() {
  const lock = LockService.getScriptLock();
  if (!lock.tryLock(1000)) {
    console.log('The last check is still busy. Nothing to do.');
    return;
  }
  try {
    key();
    const store = PropertiesService.getScriptProperties();
    const from = Number(store.getProperty('from') || Date.now());
    const done = JSON.parse(store.getProperty('done') || '[]');
    const all = sliceEmails();
    const old = all.filter((m) => m.getDate().getTime() < from);
    const sent = all.filter((m) => !old.includes(m) && done.includes(m.getId()));
    const fresh = all.filter((m) => !old.includes(m) && !sent.includes(m));
    console.log('Found ' + all.length + ': ' + old.length + ' from before ' + time(new Date(from)) + ', ' + sent.length + ' already sent, ' + fresh.length + ' new.');
    for (const email of fresh) {
      const name = 'Email of ' + time(email.getDate()) + (/credit/i.test(email.getSubject()) ? ' (money in)' : ' (money out)');
      console.log(name + ': sending.');
      const answer = send(email, name);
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

function send(email, name) {
  const started = Date.now();
  const text = plain(email).replace(/\s+/g, ' ').split(/ Best,? Team /)[0].trim().slice(0, 1900);
  if (!text) {
    console.log(name + ': its text is empty, so it was not sent. Add this payment by hand.');
    return 'done';
  }
  let answer;
  try {
    answer = UrlFetchApp.fetch(ADDRESS, {
      method: 'post',
      contentType: 'application/json',
      headers: { Authorization: key() },
      payload: JSON.stringify({ text: text, at: email.getDate().toISOString() }),
      muteHttpExceptions: true,
    });
  } catch (e) {
    console.log(name + ': could not reach the Money app (' + seconds(started) + '). It will be tried again in 5 minutes. Google says: ' + String(e.message).replace(key(), '[key]'));
    return 'later';
  }
  const code = answer.getResponseCode();
  if (code === 401) throw new Error('The key does not work. Paste the new one at the top of this script.');
  if (code !== 202 && code !== 400) {
    console.log(name + ': the Money app was not ready (' + code + ', ' + seconds(started) + '). It will be tried again in 5 minutes.');
    return 'later';
  }
  console.log(name + (code === 202 ? ': sent, the Money app says "' + answer.getContentText() + '" (' + seconds(started) + ').' : ': the Money app could not take it. Add this payment by hand.'));
  return 'done';
}

/** The text part of the email, or its HTML without the tags when there is no text part. */
function plain(email) {
  const text = email.getPlainBody() || '';
  if (text.trim()) return text;
  return email.getBody().replace(/<(style|script|head)[\s\S]*?<\/\1>/gi, ' ').replace(/<[^>]*>/g, ' ')
    .replace(/&nbsp;|&#160;/gi, ' ').replace(/&#8377;|&#x20b9;/gi, '₹').replace(/&amp;/gi, '&');
}

/** The pasted key, or the one "start" kept. */
function key() {
  const found = KEY.trim() || PropertiesService.getScriptProperties().getProperty('key') || '';
  if (!/^Bearer \S{20,}$/.test(found)) throw new Error('Paste your key at the top of this script, between the quotes, and run "start". It starts with Bearer.');
  return found;
}

function time(date) {
  return Utilities.formatDate(date, 'Asia/Kolkata', 'd MMM h:mm a');
}

function seconds(started) {
  return Math.round((Date.now() - started) / 1000) + ' s';
}
