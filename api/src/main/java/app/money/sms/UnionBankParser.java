package app.money.sms;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
class UnionBankParser implements BankParser {
    /** Union Bank of India A/c*1234 Dr Rs100.00 on 18-12-26 21:27 by MB 123456789012 Fv. RAVI, Bal Rs5000.00 Not U?... */
    private static final Pattern DEBIT = Pattern.compile(
            "A/c ?\\*(?<acct>\\d{3,6}) Dr Rs[.:]? ?(?<amt>" + SmsText.AMOUNT + ") on (?<at>\\d{2}-\\d{2}-\\d{2} \\d{2}:\\d{2}) by [A-Z]{2,6} (?<ref>\\d{6,20})"
                    + "(?: Fv\\. ?(?<party>[^,]{1,60}))?(?:, ?Bal Rs[.:]? ?(?<bal>" + SmsText.AMOUNT + "))?");
    /** Your SB A/c *1234 Credited for Rs.100.00 on 16-12-2026 12:33:39 by NEFT/ NAME UTR: ABC123 Avl Bal Rs.5000.00 -Union Bank of India */
    private static final Pattern CREDIT = Pattern.compile(
            "A/c ?\\*(?<acct>\\d{3,6}) Credited for Rs[.:]? ?(?<amt>" + SmsText.AMOUNT + ") on (?<at>\\d{2}-\\d{2}-\\d{4} \\d{2}:\\d{2}:\\d{2}) by "
                    + "(?:Mob Bk ref no (?<ref>\\d{6,20})|[A-Z]{3,5}/ ?(?<party>[^:]{1,60}?) UTR: ?(?<utr>[A-Z0-9]{6,30}))"
                    + "(?: Avl Bal Rs[.:]? ?(?<bal>" + SmsText.AMOUNT + "))?");
    private static final DateTimeFormatter SHORT = SmsText.dates("dd-MM-yy HH:mm");
    private static final DateTimeFormatter LONG = SmsText.dates("dd-MM-yyyy HH:mm:ss");

    @Override
    public String bankCode() {
        return "UNION";
    }

    @Override
    public int version() {
        return 1;
    }

    @Override
    public boolean isFrom(String text) {
        return text.toLowerCase().contains("union bank of india");
    }

    @Override
    public Optional<ParsedSms> parse(String text) {
        Matcher debit = DEBIT.matcher(text), credit = CREDIT.matcher(text);
        boolean out = debit.find(), in = credit.find();
        if (out == in) return Optional.empty(); // neither, or both: do not guess
        Matcher m = out ? debit : credit;
        LocalDateTime at = SmsText.dateOrNull(m.group("at"), out ? SHORT : LONG);
        if (at == null) return Optional.empty();
        String ref = in && m.group("ref") == null ? credit.group("utr") : m.group("ref");
        return Optional.of(new ParsedSms(in, SmsText.paise(m.group("amt")), m.group("acct"), at,
                m.group("party") == null ? null : m.group("party").strip(), ref,
                m.group("bal") == null ? null : SmsText.paise(m.group("bal"))));
    }
}
