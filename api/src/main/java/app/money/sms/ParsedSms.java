package app.money.sms;

import java.time.LocalDateTime;

/** What one bank message says. Amounts are paise. party, refNo and balance may be missing. */
public record ParsedSms(boolean moneyIn, long amount, String accountDigits, LocalDateTime at, String party, String refNo, Long balance) {}
