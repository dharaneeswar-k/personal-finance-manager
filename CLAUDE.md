# Money app: instructions for Claude

You are building a personal money tracking app for one user, Dharaneeswar (Chennai, India). He is a backend developer (Java, Spring Boot). He writes casually and wants short, direct answers in simple English.

Everything decided so far is in this folder. Read it before you write code. Do not redesign or re-plan what is already decided.

## The words he will type

| He types | You do |
|---|---|
| **START** | Read every file in "Read first", then run the phases in `docs/09-phases.md` in order, beginning at the first unfinished phase in `PROGRESS.md` |
| **CONTINUE** | Read `PROGRESS.md` and carry on from there |
| **STATUS** | Say in a few lines what is done, what is next and what you need from him |

After START, do not ask "shall I continue?" between phases. Finish a phase, prove it works, update `PROGRESS.md`, commit, go to the next one.

## Read first, in this order

1. `docs/01-product.md`: what the app is, features, what is out
2. `docs/02-ui-rules.md`: how to match the design
3. `ui-reference/`: the designs themselves. Three screens: `home`, `investments` and `add-fd`, each as `.html` and `-full@2x.png`. Open the images and look at them.
4. `docs/03-tech-stack.md`
5. `docs/04-money-rules.md`: Undiyal, transfers, income, refunds
6. `docs/05-data-and-api.md`
7. `docs/06-banks-and-sms.md`
8. `docs/07-python-models.md`
9. `docs/08-screens.md`: the screens that have no picture yet
10. `docs/09-phases.md`
11. `docs/10-testing.md`
12. `docs/11-hosting.md`
13. `docs/12-investments.md`

## Rule 1: the UI is a copy, not an inspiration

`ui-reference/home.html`, `investments.html` and `add-fd.html` are the approved screens. The built screens must look the same: same sizes, gaps, colours, corners, shadows, icons, font and words.

- Copy values from the file. Never guess a colour or a size from the picture.
- Use the SVG icons in `ui-reference/icons/` and the fonts in `ui-reference/fonts/`. Do not swap in an icon library, emoji or another font.
- Do not use a component library's default look (Material, Bootstrap, shadcn, Ant).
- Do not "improve" the design. If something seems wrong, tell him and keep the design as it is.
- A designed screen is not finished until `node ui-reference/compare.mjs <screen> <url>` prints PASS **and** you have looked at both pictures side by side. Never edit the reference files, the pictures or the limits in `compare.mjs` to make it pass.
- Screens without a picture must be built only from the pieces in `docs/02-ui-rules.md`.

## Rule 2: ask for the bank messages

He uses three banks: **slice small finance bank**, **Union Bank of India** and **ICICI Bank**. He has promised to send sample SMS messages when you need them.

- Look in `bank-sms/` first. If he has already filled in the files, use them and do not ask.
- If they are missing or empty when you reach Phase 5, **stop and ask him**, using the exact message in `docs/06-banks-and-sms.md`.
- Never invent a bank's SMS format and present it as real. No parser counts as done until it is tested on his real, masked samples.

## Rule 3: prove it works

Run the app and open it in a real browser (Playwright) at the end of every phase. Click through what you built, look at the screenshot yourself, fix what is wrong, then report. `docs/10-testing.md` has the checks. Never say something works if you did not run it. If a check cannot run here, say so plainly.

## Rule 4: money and privacy

- Store money as whole paise in `BIGINT` / `long`. Never use float or double for money.
- All dates and "today" use `Asia/Kolkata`.
- Never commit secrets, real SMS messages, statements or real balances. `bank-sms/` samples stay out of git (see `.gitignore`).
- Never log SMS text, amounts, tokens or passwords.
- Reject any message with an OTP in it and do not store it.

## When to stop and ask

Ask only for these. For everything else, take the default written in the docs, note it in `PROGRESS.md`, and carry on.

1. Bank SMS samples (Phase 5) and one sample statement per bank (Phase 8)
2. Anything that costs money, or needs an account, a card or a domain
3. Putting the app on the internet
4. Deleting his data
5. A real conflict between two files here. If the UI file and a doc disagree about looks, the UI file wins. If they disagree about how money is counted, `docs/04-money-rules.md` wins, and `docs/12-investments.md` for investments.

## How to work

- Small commits, one per finished piece. Clear message.
- Keep `PROGRESS.md` true at all times: it is how a new session picks up.
- Check the current stable version of each library before you pin it. Do not rely on memory for versions.
- Reports to him: what works now, how to open it, what you need. A few lines.
