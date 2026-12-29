# 13. Putting it on a server

For Oracle's free server there is an easier way, without a terminal: `18-oracle.md`. This page is for any other server.

A short guide for Dharaneeswar. Nothing here has been done for you: each step that needs an account, a card or a domain is yours.

## What you need first

1. **A server** with Ubuntu, 2 GB of memory or more, ARM or x86. The plan is Oracle Cloud Always Free (`11-hosting.md`). Choose the home region with care, it cannot be changed. Any small paid server works the same.
2. **A name** that points to it, such as `money.yourname.in`. HTTPS, notifications and Face ID all need one.
3. Only ports 80 and 443 open to everyone, and SSH with a key. On Oracle, open 80 and 443 in both the cloud network rules and the server's own firewall.
4. A second place for backups, away from the server: any storage that rclone knows.

Keep the GitHub repository private if you can. It has no secrets in it, but it is about your money.

## Set it up

Install Docker, get the code, then in its folder:

```bash
./setup-env.sh
```

Open `.env` on the server, choose your username, and add this line with your own name:

```
SITE=money.example.com
```

**Copy `BACKUP_KEY` into your password manager now.** Without it a backup cannot be opened, not even by you.

```bash
infra/up.sh --build
```

Open `https://` and your name. Log in, then on the iPhone: Share, Add to Home Screen, open it from there. In Settings turn on notifications, add a passkey and set up the bank SMS.

Turn on Ubuntu's automatic security updates:

```bash
sudo apt install unattended-upgrades
```

## Backup, every night

Set up the second place once with rclone. It writes the file `infra/rclone.conf`, which stays out of git:

```bash
docker run --rm -it --user "$(id -u):$(id -g)" -v "$PWD/infra:/config/rclone" rclone/rclone config
```

Then add its address to `.env`, for example `OFFSITE=b2:my-bucket/money`, and try it:

```bash
infra/backup.sh
```

Add this line with `crontab -e`, with your own folder. It runs at 2:40 at night in India when the server's clock is UTC:

```
10 21 * * * /home/ubuntu/money/infra/backup.sh >> /home/ubuntu/money/infra/backup.log 2>&1
```

It keeps 7 daily and 4 weekly copies, encrypted. Settings, Backup shows the last one. The backup inside the app (Settings, Backup) also works on a server, and can go to his Google Drive every night.

## Restore

`restore.sh` works only on an empty database, so it can never write over your data. On a new server, copy the backup and your old `.env` there, then:

```bash
infra/restore.sh backups/daily/THE-FILE
```

```bash
infra/up.sh --build
```

Try this once on your own computer before you need it.

## Update and go back

```bash
infra/update.sh
```

It makes a backup, builds, starts the new version and checks it. If it is not healthy, the old version comes back by itself. To go back later:

```bash
infra/rollback.sh
```

## Know when it is down

Use any free uptime service. Let it ask `https://YOUR-NAME/api/health` every 5 minutes. That page says only `UP`, nothing about you.

## Changing the password

The password in `.env` is used only for the first start. To change it later:

```bash
infra/password.sh
```
