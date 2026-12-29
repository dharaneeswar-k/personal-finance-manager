# 18. The free Oracle server

One link and one short form. No terminal. The app then runs all day and night at `https://YOUR-NAME.duckdns.org`.

Only you can do steps 1 and 2: Oracle wants your card and a code on your phone. Never send card details, passwords or the token in a chat.

## 1. The Oracle account

1. Open https://www.oracle.com/cloud/free/ and tap **Start for free**
2. Home region: **India South (Hyderabad)**, or **India West (Mumbai)**. It cannot be changed later
3. A credit card, or a debit card that works like one. Prepaid and virtual cards are refused
4. Never tap **Upgrade**. Without it, Oracle does not charge the card

## 2. Your free address

1. Open https://www.duckdns.org and sign in with Google
2. Type a name nobody can guess is yours, such as `blue-tiger-42`, and tap **add domain**
3. Keep the page open. The **token** at the top is needed in the next step. It is like a password

## 3. The app

1. Log in to Oracle, then open this link:
   https://cloud.oracle.com/resourcemanager/stacks/create?zipUrl=https://github.com/dharaneeswar-k/personal-finance-manager/raw/main/infra/oracle/money-oracle.zip
2. Tick that you accept Oracle's terms, then **Next**
3. Type a new password, your address name and the token. **Next**
4. Tick **Run apply**, then **Create**
5. When the job says **Succeeded**, wait some minutes, then open `https://YOUR-NAME.duckdns.org`. Until then the job's output `progress_url` shows how far it is

**"Out of host capacity"** means the region has no free server at this moment. Nothing is broken. Open the stack again later and tap **Apply**.

## 4. The first login

Change the password in the app: Settings, Password and logins. Save the new one in your password manager: without SSH there is no other way in. Then "Set up your app", a new key in Bank SMS, and the nightly copy into Google Drive. On the iPhone: Share, Add to Home Screen.

## What happens by itself

| When | What |
|---|---|
| Every 15 minutes | The address is checked. A new version is taken when all its tests on GitHub are green. If it does not start, the old one comes back |
| Every night at 2:40 | A locked backup on the server. The copy outside it is the one in Google Drive: a free server can disappear |
| Every night | Security updates of Ubuntu, with a restart when one needs it |

## How it is made

- `infra/oracle/stack/` is the form and the server, for Oracle's Resource Manager. After a change there, run `python infra/oracle/pack.py`
- `infra/oracle/install.sh` turns an empty Ubuntu into the running app. When a step fails, it tries again every minute with the newest scripts
- Only ports 80 and 443 are open. There is no SSH unless you put a key into the form
- 2 processors and 3 GB, inside the free 2 and 12. Smaller on purpose: Oracle may take back a free server whose processor, network and memory all stay under 20% for 7 days
- The repository must stay public, or the server cannot get new versions. It has no secrets in it
- The password and the token are in the server's first settings, which only you can see in your Oracle account. So change the first password in the app
- To begin again with an empty app: the stack, **Destroy**, then **Apply**. This deletes the server with everything on it

GitHub does the whole installation on every push, on the same kind of processor and Ubuntu (`infra/tests/server_check.sh`): from nothing to a login, a backup, and back after a restart. Not tried there: Oracle's own form and network, DuckDNS and the real certificate.
