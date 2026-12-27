# Money app starter kit

For you, Dharaneeswar. The AI reads `CLAUDE.md`; you only need this page.

## Start

1. Make an empty GitHub repo and unzip this kit into its root, so `CLAUDE.md` is at the top level.
2. Open the repo in Claude Code.
3. Type `START`.

If you can only drop in the ZIP itself, send it with this message:

> Unzip this into the project root, read CLAUDE.md, then START

Other words: `CONTINUE` after a break or in a new session, `STATUS` to see where it is.

## Do this first if you can

Fill in the three files in `bank-sms/` with your real bank messages, with private details changed. Then the AI does not have to stop and ask you in Phase 5. `bank-sms/README.md` says what to change.

These files are kept out of git on purpose. If your workspace starts from a GitHub repo, they won't be there, so just paste the messages in the chat when the AI asks.

## What is inside

| Path | What |
|---|---|
| `CLAUDE.md` | Main instructions for the AI |
| `PROGRESS.md` | What is done and what is next |
| `docs/` | Features, money rules, investments, tech stack, phases, testing, hosting |
| `ui-reference/` | Exact copies of the approved screens (Home, Investments, Add FD), icons, fonts, and a script that checks the build against them |
| `reference-data/` | The sample numbers shown in the designs |
| `bank-sms/` | Where your sample messages go |
| `ml/` | First set of category rules for the Python part |

To see the design, open `home.html`, `investments.html` or `add-fd.html` from `ui-reference/` in any browser. Keep them in their folder so they find the fonts.

## What it will ask you for

- Bank SMS samples, and later one statement from each bank
- Hosting accounts, when you want it online. It will not sign up or pay for anything by itself.
