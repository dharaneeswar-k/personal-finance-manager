# 6. Banks and SMS

## His banks

| Bank | Code | Samples file |
|---|---|---|
| slice small finance bank | `SLICE` | `bank-sms/slice.txt` |
| Union Bank of India | `UNION` | `bank-sms/union.txt` |
| ICICI Bank | `ICICI` | `bank-sms/icici.txt` |

Each bank is its own account and has its own parser. Cash is a fourth account, filled by hand and by ATM withdrawals.

## Ask for the samples

At the start of Phase 5, check the three files. For any bank with no samples, send him this message and wait. Do not write that bank's parser before he answers.

> Bro, I'm at the bank SMS part now. Please paste 1 or 2 real messages of each type you have, for slice, Union Bank and ICICI:
>
> 1. UPI payment (debited)
> 2. Money received (credited)
> 3. Card payment
> 4. ATM withdrawal
> 5. Failed or reversed payment
>
> Before you paste, change these: account and card digits to XX1234, balance to Rs.5000, people's names to RAVI, UPI IDs to ravi@upi, and phone and reference numbers to random digits of the same length.
>
> Keep everything else exactly the same: spaces, dots, capital letters and date style. Please don't send OTP messages.
>
> Does every UPI payment give you an SMS from each bank, or only some?

If he has samples for only one bank, build that one and carry on with the next phase. List the missing banks in `PROGRESS.md`. If he pastes something with real private details, do not repeat it back; mask it before saving it as a test.

## How a message arrives

The app cannot read SMS. His iPhone does it, with the Shortcuts app:

1. The bank's SMS arrives
2. A Shortcuts automation, set to run immediately, sees a word such as "debited"
3. It sends the text to `POST /api/ingest/sms` with the token
4. The backend reads it and saves the transaction

Only messages with a trigger word leave the phone.

## Processing steps

1. Check the token and the size
2. **OTP check first.** If the text has "OTP", "one time password" or "verification code", ignore it and store nothing
3. Tidy spaces. Make a hash for duplicates
4. Find the bank from the wording. The Shortcut may not be able to tell you the sender, so do not depend on it
5. Run that bank's parser: direction, amount, last 4 digits, date, other party, reference number, balance if present
6. Skip messages that are not a finished payment: payment requests, due reminders, offers, "will be debited", failed payments
7. Check for duplicates, then for a matching transfer
8. Guess the category: his own rules, then seed rules, then the Python model
9. Save. If the shop is unknown or the guess is weak, mark it "to check"
10. A bank message that no parser understands is saved masked, as UNKNOWN, and shown in "Payments to check" so he can enter it

## Traps

- **Both words in one message.** A payment SMS can say his account was debited *and* the other person was credited. Then both of his automations run and send the same text twice. So: never decide the direction from which automation sent it, always from his own account in the text; and drop the second copy by hash and reference number.
- Two real payments can have the same amount and shop. Use the reference number. If a message has none, treat an identical text as a duplicate only within 2 minutes.
- Amounts come as `Rs.250`, `Rs 250.00`, `INR 1,250.50`, `₹1,00,000`. Dates come in many styles. Read day before month.
- Trigger words differ. Some banks may say "spent", "sent", "received", "withdrawn" or "paid". Take the full word list from his real samples, and tell him which automations to make.
- The phone may be offline. Then the send fails and that message is lost. The monthly statement import fills the gap.
- No SMS at all for some small UPI payments is possible. Manual add and import cover it.

## slice: emails

slice sends no SMS. `infra/gmail/slice-mail.gs` runs in his own Google account (Apps Script), every 5 minutes. It finds slice's "Your UPI debit/credit transactions" emails, checks that the sender is `@slice.bank.in`, and sends the text up to "Best" to the same address with the same key. It does not need the phone, and it tries again when the server is asleep.

The email names the day but not the time. So the script adds `"at"`, when the email arrived. It is used only when it falls on the day in the email; otherwise the entry is at noon.

To find a problem: the script's log (Executions) says how many emails it found, how many are new and what the app answered. The server's log says SMS or email, which bank, in or out, and why it asks. Neither has an amount, a name, a number or the text.

## Parser rules

- One class per bank, behind one interface. Each has a version number.
- Regular expressions with named groups. Protect against slow patterns.
- Every sample becomes a test. Add changed copies: another amount, no balance, extra spaces.
- If two parsers match, or a required part is missing, do not guess: mark it "to check".

## Shortcut guide for him

Put a page in Settings called "Set up bank SMS" with these steps, his web address and a button that makes a new token and shows it once:

1. Shortcuts, Automation, +, Message
2. Message Contains: the word (one automation for each word)
3. Run Immediately
4. Add action: Get Contents of URL. Method POST, header `Authorization`, JSON body with `text` set to the message
5. Send a test and see "Received" in the app

Menu names can change between iOS versions, so ask him to confirm the steps on his phone.

Before the app is online he can use a stopgap: the same automation with "Append to Note" into a note called "Spends 2027". Build an import for that note's text in Phase 8.
