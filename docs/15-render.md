# 15. The app on Render, free

Everything can be done on the phone.

1. Open https://dashboard.render.com/blueprint/new?repo=https://github.com/dharaneeswar-k/personal-finance-manager and log in with GitHub.
2. `APP_PASSWORD`: type a new password of 10 characters or more, only for this app. Type it only in Render's form, never in a chat.
3. Tap **Apply** or **Deploy Blueprint**. The first build takes some minutes. The address is on the page of the service `money-demo` and ends with `.onrender.com`.
4. Open it in Safari. The username is `me`. Then Share, Add to Home Screen.

If `money-demo` is already there, open it, tap **Manual Deploy**, then the latest commit. It does not update by itself.

## Before real money data goes in

**Render deletes its free database after 30 days.** This setup is for looking and trying. To keep the data, use a database that stays, such as the free one of Neon (neon.com, region Singapore): put its connection string, `postgresql://...`, in `DATABASE_URL` on Render, and take the `databases` part out of `render.yaml`.

## What free means

- After 15 minutes without use the server sleeps. The app still opens at once with the last numbers. New numbers need about a minute
- While it sleeps, no notifications come, and a bank SMS can get lost because the iPhone may not wait that long. For automatic SMS, use a server that is always on
- The nightly jobs run when it wakes up. The net worth of a month is then the last day the app was open
- To change the password, change `APP_PASSWORD` in Render under Environment and save. The app starts again and logs out everywhere
- `infra/backup.sh` does not work here. Use Settings, Export to Excel, now and then

## How it is made

`render.yaml` tells Render what to do. `infra/render/` puts the web server, the backend and the Python helper into one container. During the build Java makes one practice start and remembers it. With Render's limits, 512 MB and a tenth of a processor, a start took about 55 seconds here.
