# 2. UI rules

## The reference

| File | Use |
|---|---|
| `ui-reference/home.html`, `investments.html`, `add-fd.html` | **The truth.** Every size, colour and word. They work in any browser |
| `ui-reference/home-full@2x.png`, `investments-full@2x.png`, `add-fd-full@2x.png` | Whole screens, 390 px wide, saved at 2x |
| `ui-reference/home-first-view@2x.png` | What shows first on a 390 x 844 phone |
| `ui-reference/home-amounts-hidden@2x.png` | After tapping the eye |
| `ui-reference/icons/` | The icons. 72 px picture icons, and `line-*` icons that take the text colour |
| `ui-reference/fonts.css`, `fonts/` | Anek Latin, weights 400 to 700, with ₹. Licence included |
| `ui-reference/source/` | The original design source. Only for looking up a value |
| `reference-data/home.json`, `investments.json` | The sample numbers in the designs |
| `ui-reference/compare.mjs` | Checks the build against the reference |

## Newer than the pictures

On 28 and 29 December 2026 he asked for a clearer app with the same look. These things win over the pictures, which stay as they are:

- **The menu:** Home, Spends, Pay day, +, Plan, Worth, Coach. He chose these seven places. The names are short so that each one fits at 13 px on a 360 px phone; the pages keep their full names, Net worth and Money coach. The bar is 10 px wider on each side and its + is 54 px, not 66. The pictures show Home, History, +, Plan, Reports
- **Home:** a settings button next to the bell, one question about the salary, and "Pay next" above Budgets
- **Add FD:** a dashed "Add another bank" under the three banks
- **Investments:** "Every month" under the four tiles, with his SIPs and the SIP calculator. Above it "Gold price", only when he has gold
- **Money coach:** there is no picture. Its pages use the pieces below, and three new picture icons, `calendar`, `night` and `safe`, in the style of the others. On the Coach page the violet card is a link to "Until your salary"
- **Settings, Set up your app, Backup:** there is no picture. Only the pieces below, no new icon
- **Loans and EMIs:** there is no picture. All its pages use the pieces below, and two new picture icons, `loan` and `house`, in the style of the others

The reference screens (`/__reference/...`) get the menu of the pictures from `Reference.tsx`, so `compare.mjs` still checks everything else. The new menu is checked in `e2e/menu.spec.ts`. Colours, cards, icons and type did not change: he said the UI is fine, the way to use it was not.

## How to build a designed screen

The steps say Home. Do the same for Investments and Add FD in their phase, at `/__reference/investments` and `/__reference/add-fd`.

1. Copy the markup and styles from `home.html` into React components. Keep the values as they are. Moving them into CSS variables is fine.
2. Feed the components with `reference-data/home.json` at a test-only route, `/__reference/home`. It must not exist in the production build.
3. Run:

```
npm i -D playwright pixelmatch pngjs
node ui-reference/compare.mjs home http://localhost:5173/__reference/home
```

4. Fix until it prints PASS. The size must match exactly and at most 0.1% of pixels may differ. Look at `diff.png` in `ui-compare/home/` for what is off. A small wrong colour can still pass, so also check colours against the file.
5. Then connect the same components to real data.

The comparison is exact at 390 px wide. On wider phones (up to 430 px) the content stretches with the same 20 px side padding. On a tablet or computer, centre it at 430 px at most.

## Colours

| Name | Value | Used for |
|---|---|---|
| ink | `#1B1842` | Main text |
| ink-soft | `#514E78` | Second line text |
| ground | `#ECEBFA` | Page colour under the glows |
| glow 1 to 4 | `#A9C4FF`, `#C3A8FB`, `#9FD0FA`, `#D9B4F5` | Soft background circles, positions in `home.html` |
| card violet | `linear-gradient(150deg, #6A45E6 0%, #3E22A8 100%)` | Main card only |
| on-card | `#E9E6FF` | Labels on the main card; numbers are `#FFFFFF` |
| deep violet | `#4527B0` | Number badge, links |
| plus button | `linear-gradient(160deg, #6E48F0, #1E1266)` | The + button |
| money in | `#0B6B3F` | Plus amounts |
| focus ring | `#2F6BFF` | Keyboard focus, 3 px |

Category colours (bars): Food `#CF4328`, Travel `#C98306`, Shopping `#6A44D6`, Bills `#2467D6`, Fun `#C9357F`, Health `#178A54`, Gym `#3D5A99`, Family `#0B7F7A`.

Investments, on the violet card's bar: FD `#FFFFFF`, Stocks `#B9A6FF`, Funds `#7FD6FF`, Gold `#FFD166`. Loss text: `#A8241C`, always with a minus sign.

## Glass

The `.glass` class in `home.html`: white at 56%, blur 22 px, a white border and a soft violet shadow. The main card is solid on purpose, so the number is easy to read. Keep `-webkit-backdrop-filter`, because Safari needs it.

The bottom bar is glass at 74%. It must blur what scrolls under it. Check this in WebKit as well as Chromium. If text under the bar shows through sharply, raise only the bar's white to 90% while something is under it, and keep the resting look the same.

## Type

Anek Latin everywhere. Sizes in use: 72 (Home number), 56 (number on other violet cards), 26, 24, 22 (headings), 20, 19, 18, 17, 16, 15, 14 (key under the bar), 13 (bottom bar only). Weights: 400, 500, 600. Do not go below 13 px. Numbers use `font-variant-numeric: tabular-nums`.

## Spacing and corners

- Page padding: 28 top, 20 sides and bottom. Gap between blocks: 28
- Grid gap: 12 across. 40 down between budget rows, because the icons stand 30 px above their tiles
- Corners: main card 32, glass list and Undiyal 26, tiles 24, small cards 22, badge 14, bottom bar 36
- Anything he taps is at least 44 px high

## Words

- Sentence case. Simple words. No all-caps labels.
- Say "left", not "remaining balance". Say "Payments to check", not "Uncategorised transactions".
- Rupees in Indian grouping: `₹1,00,000`. Show paise only when they are not zero.
- Buttons say what happens: "Save expense", then the message "Expense saved".
- Errors say what went wrong and what to do.
- Empty screens say what to do next.

## Behaviour

- The eye blurs every amount (`.amt`), and stays on until he turns it off. Remember it on the phone.
- When amounts are hidden, screen readers must not read them either.
- Respect Reduce Motion. Keep animation small: a coin dropping into the pot when he opens the app after a new amount went in is enough.
- Leave room for the iPhone notch and home bar with `env(safe-area-inset-*)`. Do not draw a fake status bar.
- Real `<button>`, `<a>`, `<label>` elements, labels on icon-only buttons, text contrast of at least 4.5 to 1.

## New screens

Build them only from these pieces: page ground with glows, solid violet card (at most one per screen), glass card, glass list with thin lines, budget tile, dashed "Add" tile, input box, choice chips, switch, wide violet button, back button, number badge, bottom bar, + button. Same type sizes and gaps. If a new category needs a picture icon, draw it in the same style: 72 px, simple shapes, two-tone gradient, a white highlight line, a soft oval shadow.
