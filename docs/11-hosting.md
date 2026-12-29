# 11. Hosting

He wants it free, with no sleeping or slow first load. Build and test locally first; hosting is Phase 11.

## Plan

**Since 29 December 2026: one link and one form, `docs/18-oracle.md`.** It builds the server below by itself. If Oracle has no free server or refuses his card by 15 January 2027: Neon with Render, `docs/15-render.md`.

One **Oracle Cloud Always Free** ARM server running everything with Docker Compose: Caddy, Spring Boot, Python, Postgres.

What we found on 27 December 2026. Free offers change, so check again before he signs up:

- The free ARM allowance is 2 OCPUs and 12 GB of memory. It was halved during 2026
- Some people cannot get a free ARM server because their region is full
- Oracle may take back servers it sees as idle for 7 days: processor, network and, on ARM, memory all under 20%. This app's normal memory use may stay above that. Measure it; do not run fake load
- Render's free plan sleeps after 15 minutes. Neon's free database sleeps after 5 minutes and wakes in under a second

If he cannot get the Oracle server: the same containers run on any small paid server for a few dollars a month. Ask him first.

## What he must do himself

- Create the account, and choose the home region with care (Mumbai or Hyderabad), since it cannot be changed later
- Get a domain or a free subdomain. HTTPS needs a name
- Put the secrets on the server

Never ask him to paste passwords, keys or card details in chat.

## Safety

- Only ports 80 and 443 are open to everyone. SSH by key only. Postgres and Python are never public
- Secrets come from an environment file that is not in git
- Automatic security updates
- **Backup every night**, encrypted, to a place outside Oracle, keeping 7 daily and 4 weekly copies. Test a restore. This matters because a free server can disappear
- A simple uptime check that tells him when the app is down

## Updating

Build images, save a backup, start the new version, check its health, go back to the old version if it fails. Write this as one script and test it locally.
