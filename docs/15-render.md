# 15. The app on Render, free

Everything can be done on the phone.

1. Open https://dashboard.render.com/blueprint/new?repo=https://github.com/dharaneeswar-k/personal-finance-manager and log in with GitHub.
2. `APP_PASSWORD`: type a new password of 10 characters or more, only for this app. Type it only in Render's form, never in a chat.
3. Tap **Apply** or **Deploy Blueprint**. The first build takes some minutes. The address is on the page of the service `money-demo` and ends with `.onrender.com`.
4. Open it in Safari. The username is `me`. Then Share, Add to Home Screen.

If `money-demo` is already there, open it, tap **Manual Deploy**, then the latest commit. It does not update by itself.

## Before real money data goes in

**Render deletes its free database after 30 days.** Neon has a free one without an end date. In the app: Settings, Backup, "Your free database ends on ...". It has every step: backup, a free project in Neon in Singapore, its address into `DATABASE_URL` on Render, log in, put the backup back. Then take the `databases` part out of `render.yaml`.

The whole move was tried here with the real container, from a plain database to an encrypted one: the same accounts, bills and Home afterwards. It was not tried on Neon itself.

`DATABASE_ENDS_ON`, for example `2027-01-27`, makes the app say when the day comes close. A database outside Render does not get it. For such a database `start.py` also closes connections nobody uses and searches less often for new notifications, because Neon counts only the hours its database is awake.

## What free means

- After 15 minutes without use the server sleeps. The app still opens at once with the last numbers. New numbers need about a minute
- While it sleeps, no notifications come, and a bank SMS can get lost because the iPhone may not wait that long. Settings, Backup, Every night has a switch "Also keep the app awake". The script then opens a picture of the app every 10 minutes from 7 am to 11 pm. This uses about 500 of the 750 free hours a month, and all free apps of one Render account share those. When they are used up, Render stops all of them until the next month
- The nightly jobs run when it wakes up
- Change the password in the app: Settings, Password and logins. Forgot it? Change `APP_PASSWORD` in Render under Environment and save. The app starts again with that one and logs out everywhere
- `infra/backup.sh` does not work here. Settings, Backup makes the same kind of file, by hand or every night into his Google Drive

## How it is made

`render.yaml` tells Render what to do. `infra/render/` puts the web server, the backend and the Python helper into one container. During the build Java makes one practice start and remembers it. With Render's limits, 512 MB and a tenth of a processor, a start took about 55 seconds here.
