package app.money.sms;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
class IciciParser implements BankParser {
    /** ICICI Bank Savings Account XX123 is debited for Rs 1.00 on 27-Dec-26 at 23:55:02 for payment to RAVI from UPI App. UPI Ref. No.: 123456789012. */
    private static final Pattern UPI = Pattern.compile(
            "Account X+(?<acct>\\d{3,6}) is (?<way>credited with|debited for) Rs[.:]? ?(?<amt>" + SmsText.AMOUNT + ")"
                    + " on (?<date>\\d{2}-[A-Za-z]{3}-\\d{2}) at (?<time>\\d{2}:\\d{2}:\\d{2})"
                    + " for payment (?<link>received from|to) (?<party>.{1,60}?) (?:via|from) UPI App\\. UPI Ref\\. No\\.: ?(?<ref>\\d{6,20})");
    private static final DateTimeFormatter AT = SmsText.dates("dd-MMM-yy HH:mm:ss");

    @Override
    public String bankCode() {
        return "ICICI";
    }

    @Override
    public int version() {
        return 1;
    }

    @Override
    public boolean isFrom(String text) {
        return text.toLowerCase().contains("icici bank");
    }

    @Override
    public Optional<ParsedSms> parse(String text) {
        Matcher m = UPI.matcher(text);
        if (!m.find()) return Optional.empty();
        boolean in = m.group("way").startsWith("credited");
        if (in != m.group("link").startsWith("received")) return Optional.empty();
        LocalDateTime at = SmsText.dateOrNull(m.group("date") + " " + m.group("time"), AT);
        if (at == null) return Optional.empty();
        return Optional.of(new ParsedSms(in, SmsText.paise(m.group("amt")), m.group("acct"), at, m.group("party").strip(), m.group("ref"), null));
    }
}
